"""
Floracle Machine Learning & Predictive Analytics Engine
Predicts future watering needs by analyzing capacitive soil moisture telemetry,
environmental evapotranspiration factors, pot geometry, and botanical baselines.
Integrates trained Scikit-Learn regression pipelines with physical time-series calibration.
"""

from datetime import datetime, timedelta, date, timezone
from typing import List, Dict, Any, Optional, Tuple
import numpy as np
import math
import os
import threading


def _parse_datetime(dt_raw: Any) -> Optional[datetime]:
    """Parses an ISO string or datetime into naive UTC datetime."""
    if dt_raw is None:
        return None
    if isinstance(dt_raw, datetime):
        dt = dt_raw
    elif isinstance(dt_raw, str):
        try:
            dt = datetime.fromisoformat(dt_raw.replace("Z", "+00:00"))
        except Exception:
            return None
    else:
        return None
    if dt.tzinfo is not None:
        dt = dt.astimezone(timezone.utc).replace(tzinfo=None)
    return dt


def _first_not_none(mapping: Dict[str, Any], *keys: str) -> Any:
    """Return the first value whose key is present and not None (preserving 0 / 0.0)."""
    for key in keys:
        val = mapping.get(key)
        if val is not None:
            return val
    return None

try:
    import joblib
    import pandas as pd
    from data_cleaner import SensorDataCleaner
    HAS_SKLEARN_PIPELINE = True
except ImportError:
    HAS_SKLEARN_PIPELINE = False


class WateringPredictor:
    """
    Two-Tier Hybrid Soil Moisture Depletion Predictor:
      - Tier 1: Cold-start environmental heuristic (species baseline + pot size + ambient climate)
      - Tier 2: Scikit-Learn trained ML model (RandomForest/Ridge) calibrated with active
                time-series depletion regression (OLS linear/exponential decay curve)
    """

    DEFAULT_PREDICTION_TYPE_ID = "11111111-1111-1111-1111-111111111111"  # 'WATERING'

    def __init__(self, baseline_temp_c: float = 21.0, baseline_humidity: float = 50.0):
        self.baseline_temp_c = baseline_temp_c
        self.baseline_humidity = baseline_humidity
        self._model_lock = threading.RLock()
        self.sklearn_model = None
        self.cleaner = SensorDataCleaner() if HAS_SKLEARN_PIPELINE else None
        self._load_sklearn_model()

    def _load_sklearn_model(self) -> bool:
        """Thread-safely loads serialized Scikit-learn model artifact if present."""
        if not HAS_SKLEARN_PIPELINE:
            return False

        model_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "floracle_soil_model.joblib")
        if os.path.exists(model_path):
            try:
                loaded = joblib.load(model_path)
                with self._model_lock:
                    self.sklearn_model = loaded
                return True
            except Exception as e:
                print(f"[WateringPredictor] Note: Could not load scikit-learn model ({e}), using analytical regression.")
        return False

    def reload_model(self) -> bool:
        """Hot-reloads the newly retrained production model atomically without restarting the server."""
        return self._load_sklearn_model()

    def predict(
        self,
        vessel_id: str,
        vessel_readings: List[Dict[str, Any]],
        plant_info: Dict[str, Any],
        vessel_info: Dict[str, Any],
        zone_readings: Optional[List[Dict[str, Any]]] = None,
        last_watered_at: Optional[Any] = None,
    ) -> Dict[str, Any]:
        """
        Executes prediction for a specific vessel.

        :param vessel_id: UUID of the vessel
        :param vessel_readings: List of dicts with keys: 'recorded_at' (datetime/ISO), 'soil_moisture' (int 0-100)
        :param plant_info: Dict with 'moisture_min', 'moisture_max', 'watering_benchmark_days'
        :param vessel_info: Dict with 'vessel_size' (inches diameter), 'soil_type'
        :param zone_readings: Optional list of dicts with 'air_temp', 'air_humidity', 'light'
        :return: Dict matching watering_prediction schema
        """
        moisture_min = _first_not_none(plant_info, "moisture_min")
        moisture_min = 25 if moisture_min is None else moisture_min
        moisture_max = _first_not_none(plant_info, "moisture_max")
        moisture_max = 80 if moisture_max is None else moisture_max
        benchmark_days = _first_not_none(plant_info, "watering_benchmark_days") or 7
        pot_size = _first_not_none(vessel_info, "vessel_size") or 8  # default 8-inch pot

        # Clean and sort telemetry
        clean_readings = self._clean_and_sort_readings(vessel_readings)

        # Calculate average environmental conditions
        avg_temp, avg_humidity, avg_lux = self._extract_zone_averages(zone_readings)

        # Environmental transpiration factor
        env_multiplier = self._calc_env_multiplier(avg_temp, avg_humidity, avg_lux)

        now = datetime.now()
        watered_dt = _parse_datetime(last_watered_at)

        # If a user manually logged watering more recently than the newest sensor packet
        # (or has an unpaired plant with logged waterings), base the forecast on that log
        # until fresher post-watering telemetry arrives.
        if watered_dt is not None and (not clean_readings or watered_dt > clean_readings[-1][0]):
            return self._post_watering_prediction(
                vessel_id=vessel_id,
                benchmark_days=benchmark_days,
                pot_size=pot_size,
                env_multiplier=env_multiplier,
                watered_dt=watered_dt,
                now=now,
            )

        # Check immediate need first so dry pots with sparse/short telemetry don't say OPTIMAL
        if clean_readings and clean_readings[-1][1] <= moisture_min:
            tier = "TIER_2_REGRESSION" if len(clean_readings) >= 3 else "TIER_1_COLD_START"
            return self._immediate_water_prediction(vessel_id, now, tier_used=tier)

        # If insufficient readings (< 3 readings or span < 3 hours), fallback to Tier 1 Cold Start
        if len(clean_readings) < 3 or (clean_readings[-1][0] - clean_readings[0][0]).total_seconds() < 10800:
            return self._cold_start_prediction(
                vessel_id=vessel_id,
                benchmark_days=benchmark_days,
                pot_size=pot_size,
                env_multiplier=env_multiplier,
                now=now,
            )

        # Tier 2: Extract active drying cycle (after most recent watering spike)
        cycle_readings = self._extract_current_drying_cycle(clean_readings)

        if len(cycle_readings) < 3:
            return self._cold_start_prediction(
                vessel_id=vessel_id,
                benchmark_days=benchmark_days,
                pot_size=pot_size,
                env_multiplier=env_multiplier,
                now=now,
            )

        # Calculate prediction: combine Scikit-Learn inference with active time-series regression
        hours_remaining, confidence = self._fit_depletion_regression(
            cycle_readings=cycle_readings,
            target_moisture=moisture_min,
            env_multiplier=env_multiplier,
            pot_size=pot_size,
            avg_temp=avg_temp,
            avg_humidity=avg_humidity,
            avg_lux=avg_lux
        )

        if hours_remaining is None or hours_remaining <= 0:
            predicted_date = now.date()
            confidence = max(0.85, confidence or 0.85)
            status = "NEEDS_WATER_NOW"
        else:
            predicted_dt = now + timedelta(hours=hours_remaining)
            predicted_date = predicted_dt.date()
            status = "OPTIMAL" if hours_remaining > 24 else "WATER_SOON"

        return {
            "vessel_id": vessel_id,
            "prediction_type_id": self.DEFAULT_PREDICTION_TYPE_ID,
            "predicted_date": str(predicted_date),
            "predicted_at": now.isoformat(),
            "confidence": round(float(confidence), 4),
            "hours_remaining": round(float(hours_remaining if hours_remaining is not None else 0), 1),
            "status": status,
            "tier_used": "TIER_2_REGRESSION",
            "ml_engine": self._engine_label(),
        }

    def _engine_label(self) -> str:
        with self._model_lock:
            model = self.sklearn_model
        if model is None:
            return "Analytical-OLS"
        try:
            reg_name = type(model.named_steps["regressor"]).__name__
            return f"Scikit-Learn/{reg_name}"
        except Exception:
            return "Scikit-Learn"

    def _immediate_water_prediction(
        self,
        vessel_id: str,
        now: datetime,
        tier_used: str = "TIER_2_REGRESSION",
    ) -> Dict[str, Any]:
        """Returns immediate watering alert when the latest moisture reading is already at or below threshold."""
        return {
            "vessel_id": vessel_id,
            "prediction_type_id": self.DEFAULT_PREDICTION_TYPE_ID,
            "predicted_date": str(now.date()),
            "predicted_at": now.isoformat(),
            "confidence": 0.9500,
            "hours_remaining": 0.0,
            "status": "NEEDS_WATER_NOW",
            "tier_used": tier_used,
            "ml_engine": self._engine_label(),
        }

    def _post_watering_prediction(
        self,
        vessel_id: str,
        benchmark_days: int,
        pot_size: int,
        env_multiplier: float,
        watered_dt: datetime,
        now: datetime,
    ) -> Dict[str, Any]:
        """Tier 1 post-watering countdown when a manual watering log is newer than sensor data."""
        pot_factor = math.pow(max(3.0, float(pot_size)) / 8.0, 0.35)
        cycle_hours = max(24.0, float(benchmark_days) * pot_factor / env_multiplier * 24.0)
        elapsed_hours = max(0.0, (now - watered_dt).total_seconds() / 3600.0)
        hours_remaining = max(0.0, round(cycle_hours - elapsed_hours, 1))
        predicted_date = (now + timedelta(hours=hours_remaining)).date()
        if hours_remaining <= 0:
            status = "NEEDS_WATER_NOW"
        elif hours_remaining <= 24:
            status = "WATER_SOON"
        else:
            status = "OPTIMAL"
        return {
            "vessel_id": vessel_id,
            "prediction_type_id": self.DEFAULT_PREDICTION_TYPE_ID,
            "predicted_date": str(predicted_date),
            "predicted_at": now.isoformat(),
            "confidence": 0.7200,
            "hours_remaining": hours_remaining,
            "status": status,
            "tier_used": "TIER_1_COLD_START",
            "ml_engine": "Botanical-WateringLog",
        }

    def _cold_start_prediction(
        self,
        vessel_id: str,
        benchmark_days: int,
        pot_size: int,
        env_multiplier: float,
        now: datetime,
    ) -> Dict[str, Any]:
        """Tier 1: Analytical estimation using botanical benchmark adjusted by pot size and climate."""
        pot_factor = math.pow(max(3.0, float(pot_size)) / 8.0, 0.35)
        adjusted_days = max(1.0, float(benchmark_days) * pot_factor / env_multiplier)
        predicted_date = (now + timedelta(days=adjusted_days)).date()

        return {
            "vessel_id": vessel_id,
            "prediction_type_id": self.DEFAULT_PREDICTION_TYPE_ID,
            "predicted_date": str(predicted_date),
            "predicted_at": now.isoformat(),
            "confidence": 0.6500,
            "hours_remaining": round(adjusted_days * 24.0, 1),
            "status": "OPTIMAL",
            "tier_used": "TIER_1_COLD_START",
            "ml_engine": "Botanical-ColdStart"
        }

    def _clean_and_sort_readings(self, readings: List[Dict[str, Any]]) -> List[Tuple[datetime, float]]:
        cleaned = []
        for r in readings:
            dt_raw = _first_not_none(r, "recorded_at", "valTimestamp", "val_timestamp")
            moist_raw = _first_not_none(
                r, "soil_moisture", "moisturePercent", "moisture_percent", "rawMoisture", "raw_moisture"
            )
            if dt_raw is None or moist_raw is None:
                continue

            dt = _parse_datetime(dt_raw)
            if dt is None:
                continue

            try:
                moist = float(moist_raw)
                # If reading is raw ADC (> 100), calibrate to percentage
                if moist > 100.0 and self.cleaner:
                    moist = self.cleaner.raw_adc_to_percent(moist)
            except (ValueError, TypeError):
                continue

            cleaned.append((dt, moist))

        cleaned.sort(key=lambda x: x[0])
        return cleaned

    def _extract_current_drying_cycle(
        self, readings: List[Tuple[datetime, float]]
    ) -> List[Tuple[datetime, float]]:
        """
        Scans for watering events (positive moisture jumps >= 12% between consecutive readings)
        and returns only the telemetry from the last watering event onwards.
        """
        if not readings:
            return []

        last_peak_idx = 0
        for i in range(1, len(readings)):
            prev_moist = readings[i - 1][1]
            curr_moist = readings[i][1]
            if curr_moist - prev_moist >= 12.0:
                last_peak_idx = i

        return readings[last_peak_idx:]

    def _fit_depletion_regression(
        self,
        cycle_readings: List[Tuple[datetime, float]],
        target_moisture: float,
        env_multiplier: float,
        pot_size: int = 8,
        avg_temp: float = 21.0,
        avg_humidity: float = 50.0,
        avg_lux: float = 3000.0
    ) -> Tuple[Optional[float], float]:
        """
        Fits depletion regression. If Scikit-Learn pipeline is loaded, leverages the trained
        estimator and combines with active telemetry OLS slope.
        """
        t0 = cycle_readings[0][0]
        x_hours = np.array([(r[0] - t0).total_seconds() / 3600.0 for r in cycle_readings])
        y_moist = np.array([r[1] for r in cycle_readings])

        current_moisture = y_moist[-1]
        if current_moisture <= target_moisture:
            return 0.0, 0.95

        n = len(x_hours)
        if n < 3:
            return None, 0.60

        # Calculate OLS slope
        x_mean = np.mean(x_hours)
        y_mean = np.mean(y_moist)
        denom = np.sum((x_hours - x_mean) ** 2)

        if denom == 0:
            return None, 0.50

        slope = np.sum((x_hours - x_mean) * (y_moist - y_mean)) / denom

        # Calculate Pearson R²
        y_pred = y_mean + slope * (x_hours - x_mean)
        ss_res = np.sum((y_moist - y_pred) ** 2)
        ss_tot = np.sum((y_moist - y_mean) ** 2)
        r2 = 1.0 - (ss_res / ss_tot) if ss_tot > 0 else 0.5
        r2 = max(0.1, min(0.99, r2))

        # Check if slope is negative (drying)
        if slope < -0.01:
            drying_rate_per_hour = abs(slope)
            ols_hours = (current_moisture - target_moisture) / drying_rate_per_hour
        else:
            ols_hours = 72.0  # Safe default if flat or slightly fluctuating

        # If Scikit-Learn model is available, compute ML prediction and ensemble
        if self.sklearn_model is not None and HAS_SKLEARN_PIPELINE:
            try:
                temp_c = float(avg_temp)
                hum = float(avg_humidity)
                svp = 0.61078 * math.exp((17.27 * temp_c) / (temp_c + 237.3))
                avp = svp * (hum / 100.0)
                vpd = max(0.1, svp - avp)
                log_lux = math.log10(max(1.0, float(avg_lux)))

                features = pd.DataFrame([{
                    "pot_size_inches": float(pot_size),
                    "soil_moisture_pct": float(current_moisture),
                    "soil_temp_c": float(temp_c - 1.2),
                    "ambient_temp_c": float(temp_c),
                    "ambient_humidity": float(hum),
                    "vpd": float(vpd),
                    "log_lux": float(log_lux)
                }])
                with self._model_lock:
                    model = self.sklearn_model
                sklearn_hours = float(model.predict(features)[0])
                sklearn_hours = max(1.0, sklearn_hours)

                # Weighted ensemble: 60% active sensor telemetry slope, 40% Scikit-Learn model
                combined_hours = 0.60 * ols_hours + 0.40 * sklearn_hours
                combined_confidence = max(0.85, (r2 * 0.7 + 0.3 * 0.95))
                return combined_hours, combined_confidence
            except Exception as e:
                pass

        # Fallback to pure OLS
        confidence = max(0.70, min(0.98, r2))
        return ols_hours, confidence

    def _extract_zone_averages(self, zone_readings: Optional[List[Dict[str, Any]]]) -> Tuple[float, float, float]:
        if not zone_readings:
            return self.baseline_temp_c, self.baseline_humidity, 3000.0

        temps = []
        humids = []
        luxes = []
        for r in zone_readings:
            t = _first_not_none(r, "air_temp", "ambientTemperature", "ambient_temperature")
            h = _first_not_none(r, "air_humidity", "ambientHumidity", "ambient_humidity")
            lx = _first_not_none(r, "light", "lux")
            if t is not None:
                temps.append(float(t))
            if h is not None:
                humids.append(float(h))
            if lx is not None:
                luxes.append(float(lx))

        avg_temp = float(np.mean(temps)) if temps else self.baseline_temp_c
        avg_hum = float(np.mean(humids)) if humids else self.baseline_humidity
        avg_lux = float(np.mean(luxes)) if luxes else 3000.0

        return avg_temp, avg_hum, avg_lux

    def _calc_env_multiplier(self, temp_c: float, humidity: float, lux: float) -> float:
        """Calculates environmental multiplier based on vapor pressure deficit and irradiance."""
        temp_factor = 1.0 + (temp_c - self.baseline_temp_c) * 0.04
        hum_factor = 1.0 - (humidity - self.baseline_humidity) * 0.01
        lux_factor = 1.0 + min(1.0, lux / 10000.0) * 0.15

        multiplier = temp_factor * hum_factor * lux_factor
        return max(0.4, min(2.5, multiplier))
