"""
Floracle IoT Sensor Data Cleaning & Preprocessing Pipeline
Prepares raw capacitive telemetry for Scikit-Learn regression models.
Supports both 10-bit Arduino ADC (0-1023) and 12-bit ESP32 ADC (0-4095),
filters disconnected temperature probes (-127C) and electrical faults,
detects watering events, and computes Vapor Pressure Deficit (VPD).
"""

import numpy as np
import pandas as pd
from typing import Tuple, Optional


class SensorDataCleaner:
    """
    Cleans raw telemetry from capacitive soil moisture sensors and ambient zone sensors.
    Applies botanical physics thresholds to filter sensor faults and engineer features.
    """

    # 10-bit Arduino / legacy capacitive sensor ADC bounds
    MIN_VALID_ADC = 150
    MAX_VALID_ADC = 950

    # 12-bit Nano ESP32 capacitive sensor ADC bounds
    ESP32_MIN_VALID_ADC = 200
    ESP32_MAX_VALID_ADC = 4050

    # Temperature probe physical plausibility bounds (filters DS18B20 -127C fault)
    MIN_VALID_TEMP_C = -10.0
    MAX_VALID_TEMP_C = 60.0

    WATERING_SPIKE_THRESHOLD = 15.0  # Percentage jump indicating a watering event

    # Default calibration points for capacitive soil moisture (analog reading to %)
    DEFAULT_DRY_ADC = 780
    DEFAULT_WET_ADC = 310
    ESP32_DRY_ADC = 2650
    ESP32_WET_ADC = 925

    def __init__(self, dry_adc: int = DEFAULT_DRY_ADC, wet_adc: int = DEFAULT_WET_ADC):
        self.dry_adc = dry_adc
        self.wet_adc = wet_adc

    def raw_adc_to_percent(self, raw_adc: float) -> float:
        """Converts raw capacitive sensor ADC value (auto-detecting 10-bit vs 12-bit) into 0-100% moisture."""
        if raw_adc is None or np.isnan(raw_adc):
            return np.nan

        val = float(raw_adc)
        # Auto-switch to ESP32 12-bit defaults if caller uses default 10-bit bounds on a 12-bit sample
        if val > 1023 and self.dry_adc == self.DEFAULT_DRY_ADC and self.wet_adc == self.DEFAULT_WET_ADC:
            dry, wet = self.ESP32_DRY_ADC, self.ESP32_WET_ADC
        else:
            dry, wet = self.dry_adc, self.wet_adc

        if dry <= wet:
            return np.nan

        clamped = max(wet, min(dry, val))
        pct = (dry - clamped) * 100.0 / (dry - wet)
        return float(np.clip(pct, 0.0, 100.0))

    def clean_dataframe(self, df: pd.DataFrame) -> pd.DataFrame:
        """
        Full data cleaning pipeline for Kaggle and real IoT telemetry datasets:
        1. Type enforcement and timestamp sorting
        2. Outlier and electrical anomaly removal (disconnected probes, -127C faults, ADC shorts)
        3. Preserving hardware-calibrated moisture % when valid; falling back to ADC calibration
        4. Missing value imputation and physics-based feature engineering (VPD & log_lux)
        """
        clean_df = df.copy()

        # 1. Parse timestamps and sort
        if "timestamp" in clean_df.columns:
            clean_df["timestamp"] = pd.to_datetime(clean_df["timestamp"])
            clean_df = clean_df.sort_values("timestamp").reset_index(drop=True)

        # 2. Numeric conversion for moisture & temperature columns before anomaly sanitization
        numeric_cols = [
            "pot_size_inches", "soil_moisture_pct", "soil_temp_c",
            "ambient_temp_c", "ambient_humidity", "lux",
            "depletion_rate_pct_per_hr", "hours_to_drought"
        ]
        for col in numeric_cols:
            if col in clean_df.columns:
                clean_df[col] = pd.to_numeric(clean_df[col], errors="coerce")

        # Mark invalid calibrated percentages (outside 0..100) as NaN so they get recomputed or interpolated
        if "soil_moisture_pct" in clean_df.columns:
            invalid_pct = (clean_df["soil_moisture_pct"] < 0.0) | (clean_df["soil_moisture_pct"] > 100.0)
            clean_df.loc[invalid_pct, "soil_moisture_pct"] = np.nan

        # 3. Filter electrical anomalies in raw ADC while supporting both 10-bit and 12-bit ESP32 ADC
        if "soil_moisture_raw" in clean_df.columns:
            clean_df["soil_moisture_raw"] = pd.to_numeric(clean_df["soil_moisture_raw"], errors="coerce")

            # Use 12-bit bounds when dataset contains ESP32 readings (> 1023), otherwise 10-bit bounds
            has_12bit = bool((clean_df["soil_moisture_raw"] > 1023).any())
            min_adc = self.ESP32_MIN_VALID_ADC if has_12bit else self.MIN_VALID_ADC
            max_adc = self.ESP32_MAX_VALID_ADC if has_12bit else self.MAX_VALID_ADC

            fault_mask = (clean_df["soil_moisture_raw"] < min_adc) | (clean_df["soil_moisture_raw"] > max_adc)
            clean_df.loc[fault_mask, "soil_moisture_raw"] = np.nan

            # Only derive moisture_pct from raw ADC where soil_moisture_pct is missing/corrupted
            if "soil_moisture_pct" not in clean_df.columns:
                clean_df["soil_moisture_pct"] = clean_df["soil_moisture_raw"].apply(self.raw_adc_to_percent)
            elif clean_df["soil_moisture_pct"].isna().any():
                missing_mask = clean_df["soil_moisture_pct"].isna()
                clean_df.loc[missing_mask, "soil_moisture_pct"] = (
                    clean_df.loc[missing_mask, "soil_moisture_raw"].apply(self.raw_adc_to_percent)
                )

        # 4. Sanitize disconnected probe faults (-127C DS18B20) and impossible climate values
        if "soil_temp_c" in clean_df.columns:
            temp_fault = (clean_df["soil_temp_c"] < self.MIN_VALID_TEMP_C) | (clean_df["soil_temp_c"] > self.MAX_VALID_TEMP_C)
            clean_df.loc[temp_fault, "soil_temp_c"] = np.nan

        if "ambient_temp_c" in clean_df.columns:
            amb_fault = (clean_df["ambient_temp_c"] < self.MIN_VALID_TEMP_C) | (clean_df["ambient_temp_c"] > self.MAX_VALID_TEMP_C)
            clean_df.loc[amb_fault, "ambient_temp_c"] = np.nan

        if "ambient_humidity" in clean_df.columns:
            hum_fault = (clean_df["ambient_humidity"] < 0.0) | (clean_df["ambient_humidity"] > 100.0)
            clean_df.loc[hum_fault, "ambient_humidity"] = np.nan

        # 5. Impute missing environmental values using domain baselines
        if "pot_size_inches" in clean_df.columns:
            clean_df["pot_size_inches"] = clean_df["pot_size_inches"].fillna(8.0)
        else:
            clean_df["pot_size_inches"] = 8.0

        if "ambient_temp_c" in clean_df.columns:
            clean_df["ambient_temp_c"] = clean_df["ambient_temp_c"].ffill().bfill().fillna(21.0)
        else:
            clean_df["ambient_temp_c"] = 21.0

        if "soil_temp_c" not in clean_df.columns:
            clean_df["soil_temp_c"] = clean_df["ambient_temp_c"] - 1.2
        else:
            clean_df["soil_temp_c"] = clean_df["soil_temp_c"].fillna(clean_df["ambient_temp_c"] - 1.2)

        if "ambient_humidity" in clean_df.columns:
            clean_df["ambient_humidity"] = clean_df["ambient_humidity"].ffill().bfill().fillna(50.0)
        else:
            clean_df["ambient_humidity"] = 50.0

        if "lux" in clean_df.columns:
            clean_df["lux"] = clean_df["lux"].clip(lower=0.0).ffill().bfill().fillna(2000.0)
        else:
            clean_df["lux"] = 2000.0

        if "soil_moisture_pct" in clean_df.columns:
            clean_df["soil_moisture_pct"] = (
                clean_df["soil_moisture_pct"].interpolate(method="linear").bfill().ffill()
            )

        # 6. Feature Engineering: Vapor Pressure Deficit (VPD) in kPa & log-transformed lux
        temp_c = clean_df["ambient_temp_c"]
        humidity = clean_df["ambient_humidity"]
        svp = 0.61078 * np.exp((17.27 * temp_c) / (temp_c + 237.3))
        avp = svp * (humidity / 100.0)
        clean_df["vpd"] = np.maximum(0.1, svp - avp)
        clean_df["log_lux"] = np.log10(np.maximum(1.0, clean_df["lux"]))

        return clean_df

    def segment_active_drying_cycle(self, df: pd.DataFrame) -> pd.DataFrame:
        """
        Isolates the current active drying cycle (readings recorded after the most recent watering event).
        Prevents watering jumps from corrupting regression slopes.
        """
        if len(df) < 2 or "soil_moisture_pct" not in df.columns:
            return df

        moisture_series = df["soil_moisture_pct"].values
        last_spike_idx = 0

        for i in range(1, len(moisture_series)):
            if (moisture_series[i] - moisture_series[i - 1]) >= self.WATERING_SPIKE_THRESHOLD:
                last_spike_idx = i

        return df.iloc[last_spike_idx:].reset_index(drop=True)

    def extract_features_and_target(
        self,
        df: pd.DataFrame,
        target_col: str = "hours_to_drought"
    ) -> Tuple[pd.DataFrame, Optional[pd.Series]]:
        """
        Extracts feature matrix X and target y for Scikit-Learn training.
        """
        feature_cols = [
            "pot_size_inches",
            "soil_moisture_pct",
            "soil_temp_c",
            "ambient_temp_c",
            "ambient_humidity",
            "vpd",
            "log_lux"
        ]

        available_features = [col for col in feature_cols if col in df.columns]
        X = df[available_features].copy()

        y = None
        if target_col in df.columns and df[target_col].notna().any():
            y = df[target_col].copy()

        return X, y
