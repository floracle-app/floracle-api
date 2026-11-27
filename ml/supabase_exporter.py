"""
Floracle Supabase Telemetry Exporter
Connects cleanly to PostgreSQL (Supabase), extracts raw real-world IoT telemetry
from `vessel_data`, `zone_data`, `vessel`, `plant`, and `watering_event`,
filters hardware faults (-127C disconnected probes, bench bounce tests),
segments continuous drying cycles, and exports physics-validated hourly samples
into `data/real_sensor_telemetry.csv` for automated monthly ML retraining.
"""

import os
from datetime import datetime, timedelta
from typing import Dict, Any, List, Optional, Tuple
import numpy as np
import pandas as pd

try:
    import pg8000.native as pg
    HAS_PG8000 = True
except ImportError:
    HAS_PG8000 = False


SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
DEFAULT_EXPORT_PATH = os.path.join(SCRIPT_DIR, "data", "real_sensor_telemetry.csv")

# Physics plausibility guards to separate real plant drying cycles from hardware bench tests
MIN_CYCLE_HOURS = 5.0
MIN_CYCLE_BUCKETS = 4
MIN_CYCLE_NET_DROP_PCT = 3.0
MIN_PLAUSIBLE_RATE_PCT_HR = 0.04
MAX_PLAUSIBLE_RATE_PCT_HR = 3.50
MAX_BUCKET_GAP_HOURS = 6.0
WATERING_JUMP_PCT = 12.0


def load_db_config() -> Dict[str, str]:
    """Loads database credentials from environment variables or local gitignored .env files."""
    cfg = {}
    env_candidates = [
        os.path.join(os.path.dirname(SCRIPT_DIR), ".env.properties"),
        os.path.join(os.path.dirname(SCRIPT_DIR), ".env"),
    ]
    for path in env_candidates:
        if os.path.exists(path):
            with open(path, "r") as f:
                for line in f:
                    line = line.strip()
                    if not line or line.startswith("#") or "=" not in line:
                        continue
                    k, v = line.split("=", 1)
                    cfg[k.strip()] = v.strip()

    for key in ("DB_URL", "DB_PORT", "DB_USERNAME", "DB_PASSWORD", "DATABASE_URL"):
        if os.environ.get(key):
            cfg[key] = os.environ[key]

    return cfg


def _open_pg_connection(cfg: Dict[str, str]):
    """Opens a pg8000 connection from Floracle DB config."""
    if not HAS_PG8000:
        raise RuntimeError("pg8000 is required to export telemetry from PostgreSQL/Supabase.")

    if "DATABASE_URL" in cfg and cfg["DATABASE_URL"].startswith("postgres"):
        from urllib.parse import urlparse
        parsed = urlparse(cfg["DATABASE_URL"])
        return pg.Connection(
            user=parsed.username,
            password=parsed.password,
            host=parsed.hostname,
            port=parsed.port or 5432,
            database=(parsed.path or "/postgres").lstrip("/") or "postgres",
            timeout=15,
        )

    db_url = cfg.get("DB_URL", "")
    host = db_url.replace("jdbc:postgresql://", "").split("/")[0].split(":")[0]
    port = int(cfg.get("DB_PORT", "6543"))
    user = cfg.get("DB_USERNAME", "")
    password = cfg.get("DB_PASSWORD", "")

    if not host or not user or not password:
        raise ValueError("Missing DB_URL, DB_USERNAME, or DB_PASSWORD configuration.")

    return pg.Connection(
        user=user,
        password=password,
        host=host,
        port=port,
        database="postgres",
        timeout=15,
    )


def _ols_slope_and_r2(hours: np.ndarray, moist: np.ndarray) -> Tuple[float, float]:
    """Returns (slope_pct_per_hr, r2) for a drying cycle."""
    if len(hours) < 3:
        return 0.0, 0.0
    x_mean = float(np.mean(hours))
    y_mean = float(np.mean(moist))
    denom = float(np.sum((hours - x_mean) ** 2))
    if denom <= 1e-9:
        return 0.0, 0.0
    slope = float(np.sum((hours - x_mean) * (moist - y_mean)) / denom)
    y_pred = y_mean + slope * (hours - x_mean)
    ss_res = float(np.sum((moist - y_pred) ** 2))
    ss_tot = float(np.sum((moist - y_mean) ** 2))
    r2 = 1.0 - (ss_res / ss_tot) if ss_tot > 1e-9 else 0.0
    return slope, max(0.0, min(1.0, r2))


def segment_and_label_cycles(
    hourly_df: pd.DataFrame,
    watering_timestamps: Optional[List[pd.Timestamp]] = None,
    pot_size_inches: float = 6.0,
    target_moisture_min: float = 25.0,
    vessel_id: str = "unknown",
    plant_name: str = "Unknown",
) -> Tuple[pd.DataFrame, Dict[str, Any]]:
    """
    Segments an hourly-aggregated vessel dataframe into physically validated drying cycles
    and computes `depletion_rate_pct_per_hr` and `hours_to_drought` training labels.
    Filters out bench-test high-speed sweeps and flat disconnected intervals.
    """
    stats = {"cycles_total": 0, "cycles_accepted": 0, "cycles_rejected_bench": 0, "rows_exported": 0}
    if hourly_df.empty or len(hourly_df) < MIN_CYCLE_BUCKETS:
        return pd.DataFrame(), stats

    df = hourly_df.sort_values("timestamp").reset_index(drop=True)
    w_events = sorted([pd.Timestamp(w) for w in (watering_timestamps or [])])

    # Identify cycle boundary indices
    splits = [0]
    for i in range(1, len(df)):
        gap_hrs = (df.loc[i, "timestamp"] - df.loc[i - 1, "timestamp"]).total_seconds() / 3600.0
        jump_pct = df.loc[i, "soil_moisture_pct"] - df.loc[i - 1, "soil_moisture_pct"]
        crossed_watering = any(df.loc[i - 1, "timestamp"] < wt <= df.loc[i, "timestamp"] for wt in w_events)
        if gap_hrs > MAX_BUCKET_GAP_HOURS or jump_pct >= WATERING_JUMP_PCT or crossed_watering:
            splits.append(i)
    splits.append(len(df))

    accepted_frames = []
    threshold = max(15.0, float(target_moisture_min))

    for s_idx in range(len(splits) - 1):
        start_i, end_i = splits[s_idx], splits[s_idx + 1]
        seg = df.iloc[start_i:end_i].copy().reset_index(drop=True)
        stats["cycles_total"] += 1

        if len(seg) < MIN_CYCLE_BUCKETS:
            stats["cycles_rejected_bench"] += 1
            continue

        span_hrs = (seg["timestamp"].iloc[-1] - seg["timestamp"].iloc[0]).total_seconds() / 3600.0
        net_drop = float(seg["soil_moisture_pct"].iloc[0] - seg["soil_moisture_pct"].iloc[-1])

        if span_hrs < MIN_CYCLE_HOURS or net_drop < MIN_CYCLE_NET_DROP_PCT:
            stats["cycles_rejected_bench"] += 1
            continue

        t0 = seg["timestamp"].iloc[0]
        x_hrs = np.array([(ts - t0).total_seconds() / 3600.0 for ts in seg["timestamp"]])
        y_pct = seg["soil_moisture_pct"].to_numpy(dtype=float)

        slope, r2 = _ols_slope_and_r2(x_hrs, y_pct)
        rate = -slope  # positive depletion rate in %/hr

        # Guard against synthetic potentiometer tests (e.g., 150%/hr) or stagnant flat noise
        if rate < MIN_PLAUSIBLE_RATE_PCT_HR or rate > MAX_PLAUSIBLE_RATE_PCT_HR or r2 < 0.25:
            stats["cycles_rejected_bench"] += 1
            continue

        stats["cycles_accepted"] += 1

        # Compute exact hours_to_drought if cycle reaches threshold, else project cleanly from real slope
        below_idx = seg.index[seg["soil_moisture_pct"] <= threshold].tolist()
        t_drought_observed = seg.loc[below_idx[0], "timestamp"] if below_idx else None

        rows = []
        for idx, row in seg.iterrows():
            m_pct = float(row["soil_moisture_pct"])
            if m_pct <= threshold:
                continue
            if t_drought_observed is not None and row["timestamp"] < t_drought_observed:
                hrs_rem = (t_drought_observed - row["timestamp"]).total_seconds() / 3600.0
            else:
                hrs_rem = (m_pct - threshold) / rate

            hrs_rem = float(np.clip(hrs_rem, 0.5, 400.0))
            rows.append({
                "timestamp": row["timestamp"].isoformat(),
                "pot_size_inches": float(pot_size_inches),
                "soil_moisture_raw": row["soil_moisture_raw"],
                "soil_moisture_pct": round(m_pct, 2),
                "soil_temp_c": round(float(row["soil_temp_c"]), 2),
                "ambient_temp_c": round(float(row["ambient_temp_c"]), 2),
                "ambient_humidity": round(float(row["ambient_humidity"]), 2),
                "lux": round(float(row["lux"]), 1),
                "depletion_rate_pct_per_hr": round(rate, 4),
                "hours_to_drought": round(hrs_rem, 2),
                "vessel_id": vessel_id,
                "plant_name": plant_name,
                "data_source": "supabase_hardware",
            })

        if rows:
            accepted_frames.append(pd.DataFrame(rows))
            stats["rows_exported"] += len(rows)

    if not accepted_frames:
        return pd.DataFrame(), stats
    return pd.concat(accepted_frames, ignore_index=True), stats


def export_supabase_telemetry(
    output_path: str = DEFAULT_EXPORT_PATH,
    lookback_days: Optional[int] = None,
) -> Dict[str, Any]:
    """
    Exports, cleans, segments, and persists real hardware telemetry from Supabase.
    If `lookback_days` is provided, exports the recent window and merges/deduplicates
    with existing archived real telemetry so monthly increments accumulate cleanly.
    """
    cfg = load_db_config()
    conn = _open_pg_connection(cfg)

    try:
        vessels = conn.run("""
            SELECT v.id::text, COALESCE(v.vessel_label, 'Vessel'), COALESCE(v.vessel_size, 6),
                   v.zone_id::text, COALESCE(p.common_name, 'Houseplant'),
                   COALESCE(p.moisture_min, 25)
            FROM vessel v
            LEFT JOIN plant p ON v.plant_id = p.id
        """)

        since_clause = ""
        if lookback_days is not None and lookback_days > 0:
            cutoff = (datetime.now() - timedelta(days=int(lookback_days))).strftime("%Y-%m-%d %H:%M:%S")
            since_clause = f" AND val_timestamp >= '{cutoff}'"

        all_exported = []
        per_vessel_summary = []

        for v_id, v_label, v_size, z_id, plant_name, moist_min in vessels:
            vd_rows = conn.run(f"""
                SELECT val_timestamp, soil_temperature, raw_moisture, moisture_percent
                FROM vessel_data
                WHERE vessel_id = '{v_id}' {since_clause}
                ORDER BY val_timestamp ASC
            """)
            if not vd_rows or len(vd_rows) < 4:
                continue

            vdf = pd.DataFrame(vd_rows, columns=["val_timestamp", "soil_temp_c", "soil_moisture_raw", "soil_moisture_pct"])
            vdf["timestamp"] = pd.to_datetime(vdf["val_timestamp"])
            for col in ("soil_temp_c", "soil_moisture_raw", "soil_moisture_pct"):
                vdf[col] = pd.to_numeric(vdf[col], errors="coerce")
            # Sanitize DS18B20 -127C fault & impossible moisture bounds before aggregation
            vdf.loc[(vdf["soil_temp_c"] < -10.0) | (vdf["soil_temp_c"] > 60.0), "soil_temp_c"] = np.nan
            vdf.loc[(vdf["soil_moisture_pct"] < 0.0) | (vdf["soil_moisture_pct"] > 100.0), "soil_moisture_pct"] = np.nan

            # Resample into hourly median buckets to suppress 10-second ADC jitter
            vdf["hour_bucket"] = vdf["timestamp"].dt.floor("1h")
            hourly_v = vdf.groupby("hour_bucket", as_index=False).agg({
                "soil_moisture_pct": "median",
                "soil_moisture_raw": "median",
                "soil_temp_c": "median",
            }).rename(columns={"hour_bucket": "timestamp"})

            # Attach matching zone ambient telemetry (or safe botanical fallback when zone sensor omitted)
            hourly_v["ambient_temp_c"] = np.nan
            hourly_v["ambient_humidity"] = np.nan
            hourly_v["lux"] = np.nan

            if z_id:
                zd_rows = conn.run(f"""
                    SELECT val_timestamp, ambient_temperature, ambient_humidity, lux
                    FROM zone_data
                    WHERE zone_id = '{z_id}' {since_clause}
                    ORDER BY val_timestamp ASC
                """)
                if zd_rows:
                    zdf = pd.DataFrame(zd_rows, columns=["val_timestamp", "ambient_temp_c", "ambient_humidity", "lux"])
                    zdf["timestamp"] = pd.to_datetime(zdf["val_timestamp"])
                    for col in ("ambient_temp_c", "ambient_humidity", "lux"):
                        zdf[col] = pd.to_numeric(zdf[col], errors="coerce")
                    zdf.loc[(zdf["ambient_temp_c"] < -10.0) | (zdf["ambient_temp_c"] > 55.0), "ambient_temp_c"] = np.nan
                    zdf.loc[(zdf["ambient_humidity"] < 0.0) | (zdf["ambient_humidity"] > 100.0), "ambient_humidity"] = np.nan
                    zdf["hour_bucket"] = zdf["timestamp"].dt.floor("1h")
                    hourly_z = zdf.groupby("hour_bucket", as_index=False).agg({
                        "ambient_temp_c": "median",
                        "ambient_humidity": "median",
                        "lux": "median",
                    }).rename(columns={"hour_bucket": "timestamp"})

                    hourly_v = pd.merge_asof(
                        hourly_v.sort_values("timestamp"),
                        hourly_z.sort_values("timestamp"),
                        on="timestamp",
                        direction="nearest",
                        tolerance=pd.Timedelta("2h"),
                        suffixes=("_drop", ""),
                    )
                    for drop_col in [c for c in hourly_v.columns if c.endswith("_drop")]:
                        hourly_v.drop(columns=[drop_col], inplace=True)

            # Fallback imputation if zone sensor was offline or unassigned
            hourly_v["soil_temp_c"] = hourly_v["soil_temp_c"].ffill().bfill().fillna(22.0)
            hourly_v["ambient_temp_c"] = hourly_v["ambient_temp_c"].fillna(hourly_v["soil_temp_c"] + 1.2)
            hourly_v["ambient_humidity"] = hourly_v["ambient_humidity"].fillna(50.0)
            hourly_v["lux"] = hourly_v["lux"].clip(lower=0.0).fillna(2000.0)

            # Check explicit watering logs if table exists
            waterings = []
            try:
                we_rows = conn.run(f"SELECT watered_at FROM watering_event WHERE vessel_id = '{v_id}' ORDER BY watered_at ASC")
                waterings = [r[0] for r in we_rows]
            except Exception:
                pass

            labeled_df, v_stats = segment_and_label_cycles(
                hourly_df=hourly_v,
                watering_timestamps=waterings,
                pot_size_inches=float(v_size or 6),
                target_moisture_min=float(moist_min or 25),
                vessel_id=v_id,
                plant_name=plant_name,
            )
            per_vessel_summary.append({"vessel_id": v_id, "label": v_label, "raw_rows": len(vd_rows), **v_stats})
            if not labeled_df.empty:
                all_exported.append(labeled_df)
    finally:
        conn.close()

    os.makedirs(os.path.dirname(output_path), exist_ok=True)
    new_df = pd.concat(all_exported, ignore_index=True) if all_exported else pd.DataFrame()

    # Incremental accumulation: merge with previously archived real samples on (vessel_id, timestamp)
    if lookback_days is not None and os.path.exists(output_path) and not new_df.empty:
        existing_df = pd.read_csv(output_path)
        combined = pd.concat([existing_df, new_df], ignore_index=True)
        combined = combined.drop_duplicates(subset=["vessel_id", "timestamp"], keep="last").reset_index(drop=True)
        final_df = combined
    elif not new_df.empty:
        final_df = new_df
    elif os.path.exists(output_path):
        final_df = pd.read_csv(output_path)
    else:
        final_df = pd.DataFrame(columns=[
            "timestamp", "pot_size_inches", "soil_moisture_raw", "soil_moisture_pct",
            "soil_temp_c", "ambient_temp_c", "ambient_humidity", "lux",
            "depletion_rate_pct_per_hr", "hours_to_drought", "vessel_id", "plant_name", "data_source"
        ])

    final_df.to_csv(output_path, index=False)

    return {
        "status": "EXPORT_OK",
        "output_path": output_path,
        "exported_rows": int(len(final_df)),
        "new_rows_this_run": int(len(new_df)),
        "vessels_inspected": per_vessel_summary,
        "exported_at": datetime.now().isoformat(),
    }


if __name__ == "__main__":
    import json
    summary = export_supabase_telemetry()
    print(json.dumps(summary, indent=2))
