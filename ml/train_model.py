"""
Floracle Scikit-Learn Model Training, Benchmarking & Validation Gate Pipeline
Trains regression models on combined Kaggle baseline telemetry and real Supabase
ESP32/Arduino hardware drying cycles to predict hours until next watering.
Includes 5-fold cross-validation, holdout benchmarking, physical sanity gates,
and atomic model swapping with archival backup.
"""

import os
import json
import math
import shutil
import tempfile
import joblib
import pandas as pd
import numpy as np
from datetime import datetime
from typing import Dict, Any, Optional, Tuple

from sklearn.model_selection import train_test_split, cross_val_score
from sklearn.preprocessing import StandardScaler
from sklearn.pipeline import Pipeline
from sklearn.linear_model import Ridge
from sklearn.ensemble import RandomForestRegressor, ExtraTreesRegressor
from sklearn.metrics import r2_score, mean_squared_error, mean_absolute_error

from data_cleaner import SensorDataCleaner


SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
DEFAULT_KAGGLE_PATH = os.path.join(SCRIPT_DIR, "data", "kaggle_iot_soil_moisture.csv")
DEFAULT_REAL_PATH = os.path.join(SCRIPT_DIR, "data", "real_sensor_telemetry.csv")


def compute_real_sample_weight(kaggle_count: int, real_count: int) -> float:
    """
    Adaptively weights real hardware samples relative to the foundational Kaggle baseline
    so real-world sensor calibration meaningfully shapes tree splits without drowning rare climates.
    """
    if real_count <= 0 or kaggle_count <= 0:
        return 1.0
    adaptive = (kaggle_count * 0.25) / float(real_count)
    return round(float(np.clip(adaptive, 1.5, 4.5)), 2)


def load_and_prepare_datasets(
    kaggle_path: str,
    real_path: Optional[str] = None,
) -> Tuple[pd.DataFrame, pd.DataFrame, pd.Series, np.ndarray, np.ndarray, Dict[str, Any]]:
    """Loads, cleans, and merges Kaggle baseline telemetry with optional real Supabase telemetry."""
    if not os.path.exists(kaggle_path):
        raise FileNotFoundError(f"Dataset not found at {kaggle_path}")

    cleaner = SensorDataCleaner()
    kaggle_raw = pd.read_csv(kaggle_path)
    kaggle_clean = cleaner.clean_dataframe(kaggle_raw)
    kaggle_clean["_source"] = "kaggle"

    real_clean = pd.DataFrame()
    if real_path and os.path.exists(real_path):
        real_raw = pd.read_csv(real_path)
        if not real_raw.empty:
            real_clean = cleaner.clean_dataframe(real_raw)
            real_clean["_source"] = "real"

    combined = pd.concat([kaggle_clean, real_clean], ignore_index=True) if not real_clean.empty else kaggle_clean
    X, y = cleaner.extract_features_and_target(combined, target_col="hours_to_drought")

    valid_mask = y.notna() & X.notna().all(axis=1)
    combined = combined.loc[valid_mask].reset_index(drop=True)
    X = X.loc[valid_mask].reset_index(drop=True)
    y = y.loc[valid_mask].reset_index(drop=True)
    sources = combined["_source"].to_numpy()

    kaggle_count = int(np.sum(sources == "kaggle"))
    real_count = int(np.sum(sources == "real"))
    real_weight = compute_real_sample_weight(kaggle_count, real_count)
    weights = np.where(sources == "real", real_weight, 1.0)

    stats = {
        "kaggle_samples": kaggle_count,
        "real_hardware_samples": real_count,
        "real_sample_weight": real_weight,
        "total_samples": int(len(X)),
    }
    return combined, X, y, weights, sources, stats


def validate_candidate_model(
    pipeline: Pipeline,
    feature_names: list,
    metrics: Dict[str, Any],
    min_holdout_r2: float = 0.78,
    min_cv_r2: float = 0.75,
    max_mae_hours: float = 10.0,
) -> Tuple[bool, list]:
    """
    Safety gate run before promoting a retrained model into production.
    Verifies both aggregate accuracy and physical evapotranspiration monotonicity.
    """
    failures = []
    if metrics.get("r2_score", -1.0) < min_holdout_r2:
        failures.append(f"Holdout R² {metrics.get('r2_score')} < {min_holdout_r2}")
    if metrics.get("cv_r2_mean", -1.0) < min_cv_r2:
        failures.append(f"5-fold CV R² {metrics.get('cv_r2_mean')} < {min_cv_r2}")
    if metrics.get("mae_hours", 999.0) > max_mae_hours:
        failures.append(f"MAE {metrics.get('mae_hours')}h > {max_mae_hours}h")

    # Physical sanity probes across boundary cases
    def make_row(pot, moist, temp, hum, lux):
        svp = 0.61078 * math.exp((17.27 * temp) / (temp + 237.3))
        vpd = max(0.1, svp - svp * (hum / 100.0))
        return {
            "pot_size_inches": float(pot),
            "soil_moisture_pct": float(moist),
            "soil_temp_c": float(temp - 1.2),
            "ambient_temp_c": float(temp),
            "ambient_humidity": float(hum),
            "vpd": float(vpd),
            "log_lux": float(math.log10(max(1.0, lux))),
        }

    probes = pd.DataFrame([
        make_row(8, 75, 22, 50, 2500),  # 0: wet soil
        make_row(8, 30, 22, 50, 2500),  # 1: dry soil
        make_row(8, 60, 19, 70, 800),   # 2: cool humid low-light
        make_row(8, 60, 28, 30, 8000),  # 3: hot dry bright-light
    ])[feature_names]

    preds = pipeline.predict(probes)
    if not np.all(np.isfinite(preds)) or np.any(preds < -5.0):
        failures.append(f"Non-finite or invalid predictions on physical probes: {preds.tolist()}")
    elif preds[0] <= preds[1]:
        failures.append(f"Moisture monotonicity failed: wet ({preds[0]:.1f}h) <= dry ({preds[1]:.1f}h)")
    elif preds[2] <= preds[3]:
        failures.append(f"Climate transpiration monotonicity failed: cool/humid ({preds[2]:.1f}h) <= hot/dry ({preds[3]:.1f}h)")

    return len(failures) == 0, failures


def _atomic_dump_joblib(obj: Any, target_path: str) -> None:
    target_dir = os.path.dirname(os.path.abspath(target_path))
    os.makedirs(target_dir, exist_ok=True)
    fd, tmp_path = tempfile.mkstemp(prefix=".tmp_model_", suffix=".joblib", dir=target_dir)
    os.close(fd)
    try:
        joblib.dump(obj, tmp_path, compress=3)
        os.chmod(tmp_path, 0o644)
        os.replace(tmp_path, target_path)
    finally:
        if os.path.exists(tmp_path):
            os.remove(tmp_path)


def _atomic_write_json(data: Dict[str, Any], target_path: str) -> None:
    target_dir = os.path.dirname(os.path.abspath(target_path))
    os.makedirs(target_dir, exist_ok=True)
    fd, tmp_path = tempfile.mkstemp(prefix=".tmp_meta_", suffix=".json", dir=target_dir)
    os.close(fd)
    try:
        with open(tmp_path, "w") as f:
            json.dump(data, f, indent=2)
        os.chmod(tmp_path, 0o644)
        os.replace(tmp_path, target_path)
    finally:
        if os.path.exists(tmp_path):
            os.remove(tmp_path)


def _archive_existing_artifacts(model_path: str, metadata_path: str, max_archives: int = 12) -> Optional[str]:
    if not os.path.exists(model_path):
        return None
    archive_dir = os.path.join(os.path.dirname(os.path.abspath(model_path)), "models_archive")
    os.makedirs(archive_dir, exist_ok=True)
    stamp = datetime.now().strftime("%Y%m%d_%H%M%S")
    archived_model = os.path.join(archive_dir, f"floracle_soil_model_{stamp}.joblib")
    shutil.copy2(model_path, archived_model)
    if os.path.exists(metadata_path):
        shutil.copy2(metadata_path, os.path.join(archive_dir, f"model_metadata_{stamp}.json"))

    # Prune old model archives beyond retention count
    backups = sorted([f for f in os.listdir(archive_dir) if f.startswith("floracle_soil_model_") and f.endswith(".joblib")])
    while len(backups) > max_archives:
        oldest = backups.pop(0)
        os.remove(os.path.join(archive_dir, oldest))
        meta_match = oldest.replace("floracle_soil_model_", "model_metadata_").replace(".joblib", ".json")
        if os.path.exists(os.path.join(archive_dir, meta_match)):
            os.remove(os.path.join(archive_dir, meta_match))

    return archived_model


def train_and_export_model(
    data_path: str = "data/kaggle_iot_soil_moisture.csv",
    output_model_path: str = "floracle_soil_model.joblib",
    output_metadata_path: str = "model_metadata.json",
    real_data_path: Optional[str] = "data/real_sensor_telemetry.csv",
    enforce_gate: bool = True,
    archive_previous: bool = False,
) -> Dict[str, Any]:
    print("=" * 64)
    print(" Floracle ML: Scikit-Learn Training & Validation Gate Pipeline")
    print("=" * 64)

    def resolve(p: Optional[str]) -> Optional[str]:
        if p is None:
            return None
        return p if os.path.isabs(p) else os.path.join(SCRIPT_DIR, p)

    full_data_path = resolve(data_path)
    full_real_path = resolve(real_data_path)
    full_model_path = resolve(output_model_path)
    full_metadata_path = resolve(output_metadata_path)

    print(f"[1/5] Loading Kaggle baseline: {full_data_path}")
    if full_real_path and os.path.exists(full_real_path):
        print(f"      Merging real Supabase hardware telemetry: {full_real_path}")

    _, X, y, weights, sources, data_stats = load_and_prepare_datasets(full_data_path, full_real_path)
    print(f"      Samples -> Total: {data_stats['total_samples']} "
          f"(Kaggle: {data_stats['kaggle_samples']}, Real Hardware: {data_stats['real_hardware_samples']}, "
          f"Real weight: {data_stats['real_sample_weight']}x)")

    # Stratified split by source so real hardware cycles appear proportionally in train and holdout sets
    stratify_arr = sources if (data_stats["real_hardware_samples"] >= 5 and data_stats["kaggle_samples"] >= 5) else None
    X_train, X_test, y_train, y_test, w_train, w_test, src_train, src_test = train_test_split(
        X, y, weights, sources, test_size=0.2, random_state=42, stratify=stratify_arr
    )

    candidates = {
        "Ridge": Pipeline([
            ("scaler", StandardScaler()),
            ("regressor", Ridge(alpha=1.5)),
        ]),
        "RandomForestRegressor": Pipeline([
            ("scaler", StandardScaler()),
            ("regressor", RandomForestRegressor(
                n_estimators=120,
                max_depth=10,
                min_samples_split=4,
                random_state=42,
                n_jobs=-1,
            )),
        ]),
        "ExtraTreesRegressor": Pipeline([
            ("scaler", StandardScaler()),
            ("regressor", ExtraTreesRegressor(
                n_estimators=120,
                max_depth=12,
                min_samples_split=4,
                random_state=42,
                n_jobs=-1,
            )),
        ]),
    }

    print("[2/5] Benchmarking candidate regressors (Holdout + 5-Fold CV)...")
    benchmark_results = {}
    best_name = None
    best_pipeline = None
    best_score = -1e9

    for name, pipe in candidates.items():
        cv_scores = cross_val_score(pipe, X_train, y_train, cv=5, scoring="r2")
        pipe.fit(X_train, y_train, regressor__sample_weight=w_train)
        preds = pipe.predict(X_test)
        r2 = float(r2_score(y_test, preds))
        mae = float(mean_absolute_error(y_test, preds))
        rmse = float(np.sqrt(mean_squared_error(y_test, preds)))

        real_mask = (src_test == "real")
        real_mae = float(mean_absolute_error(y_test[real_mask], preds[real_mask])) if np.any(real_mask) else None

        benchmark_results[name] = {
            "r2_score": round(r2, 4),
            "cv_r2_mean": round(float(np.mean(cv_scores)), 4),
            "cv_r2_std": round(float(np.std(cv_scores)), 4),
            "mae_hours": round(mae, 2),
            "rmse_hours": round(rmse, 2),
            "real_holdout_mae_hours": round(real_mae, 2) if real_mae is not None else None,
        }
        print(f"      [{name}] R²={r2:.4f} | CV_R²={np.mean(cv_scores):.4f} | MAE={mae:.2f}h | RMSE={rmse:.2f}h"
              + (f" | Real_MAE={real_mae:.2f}h" if real_mae is not None else ""))

        if r2 > best_score:
            best_score = r2
            best_name = name
            best_pipeline = pipe

    best_metrics = benchmark_results[best_name]

    # Refit winning pipeline on ALL cleaned data? No — keep test metrics verified first, then validate gate
    print(f"[3/5] Running safety validation gate on winner ({best_name})...")
    passed_gate, gate_failures = validate_candidate_model(best_pipeline, list(X.columns), best_metrics)
    if enforce_gate and not passed_gate:
        raise RuntimeError("Candidate model failed safety validation gate: " + "; ".join(gate_failures))

    if archive_previous:
        archived_to = _archive_existing_artifacts(full_model_path, full_metadata_path)
        if archived_to:
            print(f"[4/5] Archived prior production model to: {archived_to}")
    else:
        print("[4/5] Skipping archival (training call).")

    print(f"[5/5] Atomically saving winning model ({best_name}) to: {full_model_path}")
    _atomic_dump_joblib(best_pipeline, full_model_path)

    trained_at = datetime.now().isoformat()
    datasets_used = ["kaggle_iot_soil_moisture.csv"]
    if data_stats["real_hardware_samples"] > 0 and full_real_path:
        datasets_used.append(os.path.basename(full_real_path))

    metadata = {
        "model_version": datetime.now().strftime("v%Y.%m.%d.%H%M%S"),
        "model_name": best_name,
        "trained_at": trained_at,
        "training_dataset": " + ".join(datasets_used),
        "training_datasets": datasets_used,
        "sample_count": data_stats["total_samples"],
        "kaggle_samples": data_stats["kaggle_samples"],
        "real_hardware_samples": data_stats["real_hardware_samples"],
        "real_sample_weight": data_stats["real_sample_weight"],
        "features": list(X.columns),
        "target": "hours_to_drought",
        "metrics": best_metrics,
        "candidate_benchmarks": benchmark_results,
        "validation_gate_passed": passed_gate,
        "hyperparameters": {
            "scaler": "StandardScaler",
            "model": str(best_pipeline.named_steps["regressor"]),
        },
        "auto_retrain_schedule": "monthly (cron: 0 0 3 1 * * / 30-day catchup)",
    }

    _atomic_write_json(metadata, full_metadata_path)
    print("      Metadata updated cleanly.")
    print("=" * 64)
    return metadata


if __name__ == "__main__":
    train_and_export_model(archive_previous=True)
