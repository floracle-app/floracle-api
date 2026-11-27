"""
Unit tests for Floracle Plant Disease & Stress Predictor and Multimodal Diagnostics.
"""

import io
import unittest
from datetime import datetime, timedelta

try:
    from PIL import Image
    import torch
    import torchvision
    HAS_VISION_DEPS = True
except ImportError:
    HAS_VISION_DEPS = False

from disease_predictor import PlantDiseasePredictor


class TestDiseasePredictor(unittest.TestCase):

    def setUp(self):
        self.predictor = PlantDiseasePredictor()

    def test_models_loaded_and_healthy_plant(self):
        self.assertIsNotNone(self.predictor.stress_model)
        self.assertIsNotNone(self.predictor.disease_risk_model)
        self.assertIsNotNone(self.predictor.leaf_health_model)

        res = self.predictor.predict_disease_and_stress(
            plant_name="Spider Plant",
            sensor_summary={"moisture": 48.0, "temperature": 22.0, "soil_temp": 20.5, "humidity": 50.0, "lux": 4000.0},
            plant_limits={"moisture_min": 25, "moisture_max": 65, "temp_min": 18, "temp_max": 28, "humidity_min": 40},
        )
        self.assertTrue(res["kaggle_stress_ml"]["available"])
        self.assertTrue(res["kaggle_pathogen_risk_ml"]["available"])
        self.assertIn("disease_risk_score_pct", res)

    def test_overwatered_stagnant_triggers_root_rot_reaction(self):
        now = datetime.now()
        stagnant_readings = [
            {"recorded_at": (now - timedelta(hours=24 - i * 4)).isoformat(), "soil_moisture": 84}
            for i in range(7)
        ]
        res = self.predictor.predict_disease_and_stress(
            plant_name="Monstera",
            sensor_summary={"moisture": 84.0, "temperature": 20.0, "soil_temp": 18.5, "humidity": 65.0, "lux": 800.0},
            plant_limits={"moisture_min": 25, "moisture_max": 65, "temp_min": 18, "temp_max": 28, "humidity_min": 40},
            user_observation="Leaves are drooping and soggy",
            vessel_readings=stagnant_readings,
        )
        self.assertIn("WATER_UPTAKE_STAGNATION", res["telemetry_reactions"]["reaction_flags"])
        cond_names = [c["condition"] for c in res["probable_conditions"]]
        self.assertTrue(any("Root Rot" in c for c in cond_names))
        self.assertEqual(res["overall_health_assessment"], "HIGH_DISEASE_OR_STRESS_RISK")

    def test_high_humidity_spots_triggers_fungal_risk(self):
        res = self.predictor.predict_disease_and_stress(
            plant_name="Peace Lily",
            sensor_summary={"moisture": 62.0, "temperature": 24.5, "soil_temp": 23.0, "humidity": 84.0, "lux": 1200.0},
            plant_limits={"moisture_min": 30, "moisture_max": 75, "temp_min": 18, "temp_max": 28, "humidity_min": 40},
            user_observation="Dark leaf spots and white powdery mildew",
        )
        self.assertIn("HIGH_HUMIDITY_FUNGAL_WINDOW", res["telemetry_reactions"]["reaction_flags"])
        cond_names = [c["condition"] for c in res["probable_conditions"]]
        self.assertTrue(any("Fungal" in c or "Mildew" in c for c in cond_names))

    @unittest.skipUnless(HAS_VISION_DEPS, "torch/torchvision/Pillow not installed")
    def test_leaf_vision_inference_runs_on_image_bytes(self):
        img = Image.new("RGB", (224, 224), color=(50, 140, 60))
        buf = io.BytesIO()
        img.save(buf, format="JPEG")
        vision_res = self.predictor.predict_leaf_image(buf.getvalue())
        self.assertTrue(vision_res["available"])
        self.assertIn(vision_res["label"], ("HEALTHY", "UNHEALTHY_OR_DISEASED"))
        self.assertGreaterEqual(vision_res["confidence"], 0.5)


if __name__ == "__main__":
    unittest.main()
