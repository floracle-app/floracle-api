"""
Unit & Integration Tests for Floracle Scikit-Learn ML Pipeline
Tests data cleaner, outlier filtering, model training, and prediction integration.
"""

import unittest
import os
import pandas as pd
import numpy as np
from datetime import datetime, timedelta

from data_cleaner import SensorDataCleaner
from predictor import WateringPredictor
from train_model import train_and_export_model


class TestScikitLearnMLPipeline(unittest.TestCase):

    def setUp(self):
        self.cleaner = SensorDataCleaner()
        self.predictor = WateringPredictor()

    def test_raw_adc_conversion(self):
        """Validates that raw analog capacitive ADC values convert correctly to 0-100%."""
        # 780 = dry (0%), 310 = wet (100%)
        dry_pct = self.cleaner.raw_adc_to_percent(780)
        wet_pct = self.cleaner.raw_adc_to_percent(310)
        mid_pct = self.cleaner.raw_adc_to_percent(545)

        self.assertAlmostEqual(dry_pct, 0.0, places=1)
        self.assertAlmostEqual(wet_pct, 100.0, places=1)
        self.assertAlmostEqual(mid_pct, 50.0, places=1)

    def test_data_cleaning_filters_anomalies(self):
        """Validates that disconnected sensor spikes and negative shorts are filtered."""
        dirty_data = pd.DataFrame([
            {"timestamp": "2026-10-01T08:00:00", "soil_moisture_raw": 1023, "ambient_temp_c": 22.0, "ambient_humidity": 50.0, "lux": 1000}, # spike fault
            {"timestamp": "2026-10-01T10:00:00", "soil_moisture_raw": -10,  "ambient_temp_c": 22.5, "ambient_humidity": None, "lux": None},  # short + missing
            {"timestamp": "2026-10-01T12:00:00", "soil_moisture_raw": 450,  "ambient_temp_c": 23.0, "ambient_humidity": 48.0, "lux": 3000},
            {"timestamp": "2026-10-01T14:00:00", "soil_moisture_raw": 460,  "ambient_temp_c": 23.5, "ambient_humidity": 46.0, "lux": 3500},
        ])

        cleaned = self.cleaner.clean_dataframe(dirty_data)
        
        # Verify no NaN remains in key columns
        self.assertFalse(cleaned["ambient_humidity"].isna().any())
        self.assertFalse(cleaned["lux"].isna().any())
        self.assertFalse(cleaned["soil_moisture_pct"].isna().any())
        self.assertIn("vpd", cleaned.columns)
        self.assertIn("log_lux", cleaned.columns)

    def test_watering_spike_segmentation(self):
        """Validates that a sudden jump in moisture isolates the post-watering cycle."""
        telemetry = pd.DataFrame([
            {"timestamp": "2026-10-01T08:00:00", "soil_moisture_pct": 35.0},
            {"timestamp": "2026-10-01T10:00:00", "soil_moisture_pct": 33.0},
            {"timestamp": "2026-10-01T12:00:00", "soil_moisture_pct": 31.0},
            # Watering event
            {"timestamp": "2026-10-01T14:00:00", "soil_moisture_pct": 82.0},
            {"timestamp": "2026-10-01T16:00:00", "soil_moisture_pct": 80.5},
            {"timestamp": "2026-10-01T18:00:00", "soil_moisture_pct": 79.0},
        ])

        segmented = self.cleaner.segment_active_drying_cycle(telemetry)
        self.assertEqual(len(segmented), 3)
        self.assertEqual(segmented.iloc[0]["soil_moisture_pct"], 82.0)

    def test_sklearn_model_training_and_accuracy(self):
        """Validates that Scikit-Learn training runs and achieves R² >= 0.90."""
        metadata = train_and_export_model()
        self.assertIn("metrics", metadata)
        self.assertGreaterEqual(metadata["metrics"]["r2_score"], 0.90)
        self.assertLess(metadata["metrics"]["mae_hours"], 15.0)

    def test_predictor_uses_sklearn_model(self):
        """Validates that WateringPredictor loads the trained model and performs inference."""
        self.assertIsNotNone(self.predictor.sklearn_model)

        now = datetime.now()
        readings = [
            {"recorded_at": (now - timedelta(hours=48)).isoformat(), "soil_moisture": 75.0},
            {"recorded_at": (now - timedelta(hours=24)).isoformat(), "soil_moisture": 68.0},
            {"recorded_at": now.isoformat(), "soil_moisture": 62.0},
        ]
        result = self.predictor.predict(
            vessel_id="test-vessel-sklearn",
            vessel_readings=readings,
            plant_info={"moisture_min": 25, "moisture_max": 80, "watering_benchmark_days": 7},
            vessel_info={"vessel_size": 8, "soil_type": "Standard"},
            zone_readings=[{"air_temp": 22.0, "air_humidity": 50.0, "light": 3000}]
        )

        self.assertEqual(result["tier_used"], "TIER_2_REGRESSION")
        self.assertIn("Scikit-Learn", result.get("ml_engine", ""))
        self.assertGreater(result["hours_remaining"], 0)
        self.assertGreater(result["confidence"], 0.85)


if __name__ == "__main__":
    unittest.main()
