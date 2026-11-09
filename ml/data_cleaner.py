"""
Floracle IoT Sensor Data Cleaning & Preprocessing Pipeline
Prepares raw capacitive telemetry for Scikit-Learn regression models.
Handles ADC noise filtering, missing value imputation, watering spike segmentation,
and evapotranspiration feature engineering.
"""

import math
import numpy as np
import pandas as pd
from typing import Tuple, Dict, Any, List, Optional
from datetime import datetime


class SensorDataCleaner:
    """
    Cleans raw telemetry from capacitive soil moisture sensors and DHT/lux sensors.
    Applies botanical physics thresholds to filter sensor faults and engineer features.
    """

    # Capacitive sensor ADC bounds (ESP32 ADC is 0-4095, Arduino ADC is 0-1023)
    MIN_VALID_ADC = 150
    MAX_VALID_ADC = 950
    WATERING_SPIKE_THRESHOLD = 15.0  # Percentage jump indicating a watering event

    # Default calibration points for capacitive soil moisture (analog reading to %)
    DEFAULT_DRY_ADC = 780
    DEFAULT_WET_ADC = 310

    def __init__(self, dry_adc: int = DEFAULT_DRY_ADC, wet_adc: int = DEFAULT_WET_ADC):
        self.dry_adc = dry_adc
        self.wet_adc = wet_adc

    def raw_adc_to_percent(self, raw_adc: float) -> float:
        """Converts raw capacitive sensor ADC value into 0-100% moisture."""
        if raw_adc is None or np.isnan(raw_adc):
            return np.nan
        # Clamping raw ADC to valid hardware bounds
        clamped = max(self.wet_adc, min(self.dry_adc, raw_adc))
        pct = (self.dry_adc - clamped) * 100.0 / (self.dry_adc - self.wet_adc)
        return float(np.clip(pct, 0.0, 100.0))

    def clean_dataframe(self, df: pd.DataFrame) -> pd.DataFrame:
        """
        Full data cleaning pipeline for Kaggle and IoT telemetry datasets:
        1. Type enforcement and timestamp sorting
        2. Outlier and electrical anomaly removal (ADC shorts and floating pins)
        3. Missing value imputation
        4. Physics-based feature engineering (VPD / evapotranspiration factor)
        """
        clean_df = df.copy()

        # 1. Parse timestamps and sort
        if "timestamp" in clean_df.columns:
            clean_df["timestamp"] = pd.to_datetime(clean_df["timestamp"])
            clean_df = clean_df.sort_values("timestamp").reset_index(drop=True)

        # 2. Filter electrical anomalies in raw ADC (e.g., disconnected sensor = 1023, short = <0)
        if "soil_moisture_raw" in clean_df.columns:
            clean_df["soil_moisture_raw"] = pd.to_numeric(clean_df["soil_moisture_raw"], errors="coerce")
            
            # Identify hardware faults
            fault_mask = (clean_df["soil_moisture_raw"] < self.MIN_VALID_ADC) | \
                         (clean_df["soil_moisture_raw"] > self.MAX_VALID_ADC)
            clean_df.loc[fault_mask, "soil_moisture_raw"] = np.nan

            # Recalculate moisture percentage if missing or corrupted
            if "soil_moisture_pct" not in clean_df.columns or clean_df["soil_moisture_pct"].isna().any():
                clean_df["soil_moisture_pct"] = clean_df["soil_moisture_raw"].apply(self.raw_adc_to_percent)

        # 3. Numeric conversion for environmental variables
        numeric_cols = [
            "pot_size_inches", "soil_moisture_pct", "soil_temp_c",
            "ambient_temp_c", "ambient_humidity", "lux",
            "depletion_rate_pct_per_hr", "hours_to_drought"
        ]
        for col in numeric_cols:
            if col in clean_df.columns:
                clean_df[col] = pd.to_numeric(clean_df[col], errors="coerce")

        # 4. Impute missing environmental values using domain baselines
        clean_df["pot_size_inches"] = clean_df.get("pot_size_inches", pd.Series(8.0, index=clean_df.index)).fillna(8.0)
        clean_df["ambient_temp_c"] = clean_df.get("ambient_temp_c", pd.Series(21.0, index=clean_df.index)).ffill().bfill().fillna(21.0)
        
        if "soil_temp_c" not in clean_df.columns:
            clean_df["soil_temp_c"] = clean_df["ambient_temp_c"] - 1.2
        else:
            clean_df["soil_temp_c"] = clean_df["soil_temp_c"].fillna(clean_df["ambient_temp_c"] - 1.2)

        clean_df["ambient_humidity"] = clean_df.get("ambient_humidity", pd.Series(50.0, index=clean_df.index)).ffill().bfill().fillna(50.0)
        clean_df["lux"] = clean_df.get("lux", pd.Series(2000.0, index=clean_df.index)).ffill().bfill().fillna(2000.0)

        # Drop rows where target moisture or label remains null after filtering
        if "soil_moisture_pct" in clean_df.columns:
            clean_df["soil_moisture_pct"] = clean_df["soil_moisture_pct"].interpolate(method="linear").bfill().ffill()

        # 5. Feature Engineering: Vapor Pressure Deficit (VPD) in kPa
        # VPD reflects environmental evapotranspiration demand (how fast dry air pulls moisture from soil)
        temp_c = clean_df["ambient_temp_c"]
        humidity = clean_df["ambient_humidity"]
        svp = 0.61078 * np.exp((17.27 * temp_c) / (temp_c + 237.3))  # Saturation vapor pressure (kPa)
        avp = svp * (humidity / 100.0)                                # Actual vapor pressure (kPa)
        clean_df["vpd"] = np.maximum(0.1, svp - avp)

        # Log-transformed lux for linear light response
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
            # Positive jump exceeding threshold indicates a watering event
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
        
        # Ensure all feature columns exist
        available_features = [col for col in feature_cols if col in df.columns]
        X = df[available_features].copy()
        
        y = None
        if target_col in df.columns and df[target_col].notna().any():
            y = df[target_col].copy()

        return X, y
