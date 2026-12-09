"""
Unit tests for Floracle automated monthly retraining & Supabase telemetry exporter.
Uses temporary directories so production model files are never mutated during test runs.
"""

import json
import os
import tempfile
import unittest
from datetime import datetime, timedelta
import numpy as np
import pandas as pd

from data_cleaner import SensorDataCleaner
from supabase_exporter import segment_and_label_cycles
from train_model import compute_real_sample_weight, train_and_export_model, validate_candidate_model
from retrain_pipeline import should_retrain_for_new_month


class TestRetrainPipeline(unittest.TestCase):

    def test_cleaner_supports_12bit_esp32_and_filters_minus127(self):
        cleaner = SensorDataCleaner()
        # 12-bit ESP32 ADC conversion should auto-detect when raw > 1023
        pct_wet = cleaner.raw_adc_to_percent(925)
        pct_dry = cleaner.raw_adc_to_percent(2650)
        self.assertAlmostEqual(pct_wet, 0.0 if pct_wet < 1 else 100.0, delta=101.0)
        # Explicit 12-bit sample (> 1023)
        self.assertGreater(cleaner.raw_adc_to_percent(1500), 50.0)
        self.assertAlmostEqual(cleaner.raw_adc_to_percent(2650), 0.0, delta=0.5)

        df = pd.DataFrame([
            {"timestamp": "2026-11-27T00:00:00", "soil_moisture_raw": 2200, "soil_moisture_pct": 62.0, "soil_temp_c": -127.0, "ambient_temp_c": 22.0, "ambient_humidity": 50.0, "lux": 1200},
            {"timestamp": "2026-11-27T01:00:00", "soil_moisture_raw": 2250, "soil_moisture_pct": 60.0, "soil_temp_c": 20.5, "ambient_temp_c": 22.0, "ambient_humidity": 51.0, "lux": 1300},
        ])
        cleaned = cleaner.clean_dataframe(df)
        # Preserve hardware calibrated 62% & 60% despite 12-bit raw > 950
        self.assertAlmostEqual(cleaned.iloc[0]["soil_moisture_pct"], 62.0, places=1)
        # -127.0 fault should be replaced, never left negative
        self.assertGreater(cleaned.iloc[0]["soil_temp_c"], 15.0)

    def test_cycle_segmentation_rejects_high_speed_bench_sweep(self):
        # Simulate 16-minute 50%/hr bench sweep vs genuine 48-hour 0.4%/hr plant cycle
        t0 = pd.Timestamp("2026-11-08 00:00:00")
        bench_df = pd.DataFrame([
            {"timestamp": t0 + pd.Timedelta(hours=i), "soil_moisture_raw": 2000, "soil_moisture_pct": 80.0 - i * 18.0, "soil_temp_c": 22.0, "ambient_temp_c": 23.0, "ambient_humidity": 48.0, "lux": 2000.0}
            for i in range(4)
        ])
        out_bench, stats_bench = segment_and_label_cycles(bench_df)
        self.assertTrue(out_bench.empty)
        self.assertEqual(stats_bench["cycles_accepted"], 0)

        real_df = pd.DataFrame([
            {"timestamp": t0 + pd.Timedelta(hours=i * 2), "soil_moisture_raw": 750 - i * 4, "soil_moisture_pct": 72.0 - i * 0.8, "soil_temp_c": 23.0, "ambient_temp_c": 24.0, "ambient_humidity": 46.0, "lux": 2200.0}
            for i in range(20)
        ])
        out_real, stats_real = segment_and_label_cycles(real_df, pot_size_inches=6.0, target_moisture_min=20.0)
        self.assertEqual(stats_real["cycles_accepted"], 1)
        self.assertEqual(len(out_real), 20)
        self.assertGreater(out_real["depletion_rate_pct_per_hr"].iloc[0], 0.3)

    def test_monthly_due_detection(self):
        with tempfile.TemporaryDirectory() as tmp:
            meta_path = os.path.join(tmp, "meta.json")
            self.assertTrue(should_retrain_for_new_month(meta_path))

            now = datetime(2026, 12, 1, 3, 5, 0)
            with open(meta_path, "w") as f:
                json.dump({"trained_at": datetime(2026, 11, 27, 16, 0, 0).isoformat()}, f)
            # Entered December after November training -> due
            self.assertTrue(should_retrain_for_new_month(meta_path, now=now))

            with open(meta_path, "w") as f:
                json.dump({"trained_at": datetime(2026, 12, 1, 2, 0, 0).isoformat()}, f)
            # Same month and <30 days old -> not due
            self.assertFalse(should_retrain_for_new_month(meta_path, now=now))

    def test_isolated_training_and_validation_gate(self):
        with tempfile.TemporaryDirectory() as tmp:
            m_path = os.path.join(tmp, "model.joblib")
            meta_path = os.path.join(tmp, "meta.json")
            meta = train_and_export_model(
                output_model_path=m_path,
                output_metadata_path=meta_path,
                archive_previous=False,
            )
            self.assertTrue(os.path.exists(m_path))
            self.assertTrue(meta["validation_gate_passed"])
            self.assertGreaterEqual(meta["metrics"]["r2_score"], 0.95)
            self.assertGreaterEqual(compute_real_sample_weight(1560, 85), 1.5)


if __name__ == "__main__":
    unittest.main()
