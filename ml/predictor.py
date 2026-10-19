"""
Floracle Machine Learning & Predictive Analytics Engine
Predicts future watering needs by analyzing capacitive soil moisture telemetry,
environmental evapotranspiration factors, pot geometry, and botanical baselines.
"""

from datetime import datetime, timedelta, date
from typing import List, Dict, Any, Optional, Tuple
import numpy as np
import math


class WateringPredictor:
    """
    Two-Tier Hybrid Soil Moisture Depletion Predictor:
      - Tier 1: Cold-start environmental heuristic (species baseline + pot size + ambient climate)
      - Tier 2: Dynamic time-series depletion regression (OLS linear/exponential decay curve)
    """

    DEFAULT_PREDICTION_TYPE_ID = "11111111-1111-1111-1111-111111111111"  # 'WATERING'

    def __init__(self, baseline_temp_c: float = 21.0, baseline_humidity: float = 50.0):
        self.baseline_temp_c = baseline_temp_c
        self.baseline_humidity = baseline_humidity

    def predict(
        self,
        vessel_id: str,
        vessel_readings: List[Dict[str, Any]],
        plant_info: Dict[str, Any],
        vessel_info: Dict[str, Any],
        zone_readings: Optional[List[Dict[str, Any]]] = None,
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
        moisture_min = plant_info.get("moisture_min") or 25
        moisture_max = plant_info.get("moisture_max") or 80
        benchmark_days = plant_info.get("watering_benchmark_days") or 7
        pot_size = vessel_info.get("vessel_size") or 8  # default 8-inch pot

        # Check data availability
        clean_readings = self._clean_and_sort_readings(vessel_readings)

        # Calculate average environmental conditions
        avg_temp, avg_humidity, avg_lux = self._extract_zone_averages(zone_readings)

        # Environmental transpiration factor
        env_multiplier = self._calc_env_multiplier(avg_temp, avg_humidity, avg_lux)

        now = datetime.now()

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

        # Fit decay regression
        hours_remaining, confidence = self._fit_depletion_regression(
            cycle_readings=cycle_readings,
            target_moisture=moisture_min,
            env_multiplier=env_multiplier,
        )

        if hours_remaining is None or hours_remaining <= 0:
            # Moisture is already at or below critical threshold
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
        # Pot size scale: Larger pots retain water longer (~exponent 0.35)
        pot_factor = math.pow(max(3.0, float(pot_size)) / 8.0, 0.35)

        adjusted_days = max(1.0, float(benchmark_days) * pot_factor / env_multiplier)
        predicted_date = (now + timedelta(days=adjusted_days)).date()

        return {
            "vessel_id": vessel_id,
            "prediction_type_id": self.DEFAULT_PREDICTION_TYPE_ID,
            "predicted_date": str(predicted_date),
            "predicted_at": now.isoformat(),
            "confidence": 0.6500,  # Baseline confidence for uncalibrated cold-start
            "hours_remaining": round(adjusted_days * 24.0, 1),
            "status": "OPTIMAL",
            "tier_used": "TIER_1_COLD_START",
        }

    def _clean_and_sort_readings(self, readings: List[Dict[str, Any]]) -> List[Tuple[datetime, float]]:
        cleaned = []
        for r in readings:
            dt_raw = r.get("recorded_at")
            moist_raw = r.get("soil_moisture")
            if dt_raw is None or moist_raw is None:
                continue

            if isinstance(dt_raw, str):
                try:
                    dt = datetime.fromisoformat(dt_raw.replace("Z", "+00:00"))
                except Exception:
                    continue
            elif isinstance(dt_raw, datetime):
                dt = dt_raw
            else:
                continue

            try:
                moist = float(moist_raw)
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
            # Jump indicates watering
            if curr_moist - prev_moist >= 12.0:
                last_peak_idx = i

        return readings[last_peak_idx:]

    def _fit_depletion_regression(
        self,
        cycle_readings: List[Tuple[datetime, float]],
        target_moisture: float,
        env_multiplier: float,
    ) -> Tuple[Optional[float], float]:
        """
        Fits OLS regression (Moisture vs Hours elapsed) across the active cycle.
        Returns: (hours_remaining, confidence)
        """
        t0 = cycle_readings[0][0]
        x_hours = np.array([(r[0] - t0).total_seconds() / 3600.0 for r in cycle_readings])
        y_moist = np.array([r[1] for r in cycle_readings])

        current_moisture = y_moist[-1]
        if current_moisture <= target_moisture:
            return 0.0, 0.95

        # Fit linear regression: y = beta_0 + beta_1 * x
        n = len(x_hours)
        if n < 3:
            return None, 0.60

        # Calculate slope (rate of change per hour)
        x_mean = np.mean(x_hours)
        y_mean = np.mean(y_moist)
        denom = np.sum((x_hours - x_mean) ** 2)

        if denom == 0:
            return None, 0.60

        slope = np.sum((x_hours - x_mean) * (y_moist - y_mean)) / denom
        intercept = y_mean - slope * x_mean

        # Calculate R^2
        y_pred = intercept + slope * x_hours
        ss_tot = np.sum((y_moist - y_mean) ** 2)
        ss_res = np.sum((y_moist - y_pred) ** 2)
        r2 = 1.0 - (ss_res / ss_tot) if ss_tot > 0 else 0.5
        r2 = max(0.0, min(1.0, r2))

        # Expected drying slope should be negative.
        # If slope is positive (e.g. sensor drift or minor fluctuation), fallback to slight nominal decay.
        if slope >= -0.01:
            effective_slope = -0.25 * env_multiplier  # default -0.25% per hour
            confidence = 0.70
        else:
            effective_slope = slope * env_multiplier
            # Confidence scales with R^2 and data density
            data_density = min(1.0, n / 24.0)
            confidence = min(0.98, max(0.70, (r2 * 0.7) + (data_density * 0.3)))

        # Calculate time until target_moisture is reached
        moisture_deficit = current_moisture - target_moisture
        hours_remaining = moisture_deficit / abs(effective_slope)

        return hours_remaining, confidence

    def _extract_zone_averages(
        self, zone_readings: Optional[List[Dict[str, Any]]]
    ) -> Tuple[float, float, float]:
        if not zone_readings:
            return self.baseline_temp_c, self.baseline_humidity, 500.0

        temps, humidities, luxes = [], [], []
        for z in zone_readings:
            t = z.get("air_temp")
            h = z.get("air_humidity")
            l = z.get("light")
            if t is not None:
                temps.append(float(t))
            if h is not None:
                humidities.append(float(h))
            if l is not None:
                luxes.append(float(l))

        avg_t = np.mean(temps) if temps else self.baseline_temp_c
        avg_h = np.mean(humidities) if humidities else self.baseline_humidity
        avg_l = np.mean(luxes) if luxes else 500.0
        return float(avg_t), float(avg_h), float(avg_l)

    def _calc_env_multiplier(self, temp: float, humidity: float, lux: float) -> float:
        """
        Evapotranspiration multiplier:
          - Higher temp -> increases drying
          - Lower humidity -> increases drying
          - Higher lux (sunlight) -> increases transpiration
        """
        temp_delta = (temp - self.baseline_temp_c) * 0.025
        humidity_delta = (self.baseline_humidity - humidity) * 0.015
        lux_delta = (lux / 5000.0) * 0.05

        multiplier = 1.0 + temp_delta + humidity_delta + lux_delta
        return max(0.5, min(2.5, multiplier))
