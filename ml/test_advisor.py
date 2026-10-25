import unittest
from advisor import PlantHealthAdvisor

class TestAdvisor(unittest.TestCase):
    def setUp(self):
        self.advisor = PlantHealthAdvisor()

    def test_cold_draft_yellow_leaves(self):
        res = self.advisor.diagnose(
            plant_name="Monstera Deliciosa",
            user_observation="Bottom leaves are turning yellow, placed near a drafty window",
            sensor_summary={"moisture": 35, "temperature": 15.0, "humidity": 45.0, "lux": 4500},
            plant_limits={"moisture_min": 25, "moisture_max": 70, "temp_min": 18.0, "temp_max": 28.0}
        )
        self.assertIn("Cold draft", res["diagnosis"])
        self.assertEqual(res["urgency"], "MODERATE")
        self.assertTrue(len(res["action_items"]) > 0)
        print("[PASS] Cold Draft & Yellow Leaves Test:", res["diagnosis"])

    def test_overwatering_wilting(self):
        res = self.advisor.diagnose(
            plant_name="Fiddle Leaf Fig",
            user_observation="Leaves are drooping and wilting",
            sensor_summary={"moisture": 85, "temperature": 23.0, "humidity": 55.0, "lux": 8000},
            plant_limits={"moisture_min": 30, "moisture_max": 70, "temp_min": 18.0, "temp_max": 28.0}
        )
        self.assertIn("rot", res["diagnosis"].lower())
        self.assertEqual(res["urgency"], "CRITICAL")
        print("[PASS] Overwatering & Wilting Rot Test:", res["diagnosis"])

    def test_dry_air_brown_tips(self):
        res = self.advisor.diagnose(
            plant_name="Calathea",
            user_observation="Tips of leaves are brown and crispy",
            sensor_summary={"moisture": 45, "temperature": 21.0, "humidity": 28.0, "lux": 3000},
            plant_limits={"moisture_min": 35, "moisture_max": 75, "temp_min": 18.0, "temp_max": 26.0, "humidity_min": 50.0}
        )
        self.assertIn("humidity", res["diagnosis"].lower())
        self.assertEqual(res["urgency"], "MODERATE")
        print("[PASS] Low Humidity & Brown Tips Test:", res["diagnosis"])

if __name__ == "__main__":
    unittest.main()
