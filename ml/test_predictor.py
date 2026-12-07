"""
Unit and Integration Tests for Floracle ML Engine
"""

import unittest
from datetime import datetime, timedelta
from predictor import WateringPredictor
from synthetic_data import generate_drying_cycle


class TestWateringPredictor(unittest.TestCase):

    def setUp(self):
        self.predictor = WateringPredictor()
        self.vessel_id = "a1b2c3d4-e5f6-7890-abcd-ef1234567890"
        self.plant_info = {
            "moisture_min": 25,
            "moisture_max": 80,
            "watering_benchmark_days": 7,
        }
        self.vessel_info = {
            "vessel_size": 8,  # 8-inch pot
            "soil_type": "Standard Potting Mix",
        }

    def test_cold_start_fallback(self):
        """When fewer than 3 readings are available, fallback to Tier 1 Cold Start."""
        readings = [
            {"recorded_at": datetime.now().isoformat(), "soil_moisture": 70}
        ]
        result = self.predictor.predict(
            vessel_id=self.vessel_id,
            vessel_readings=readings,
            plant_info=self.plant_info,
            vessel_info=self.vessel_info,
        )

        self.assertEqual(result["tier_used"], "TIER_1_COLD_START")
        self.assertEqual(result["vessel_id"], self.vessel_id)
        self.assertEqual(result["prediction_type_id"], WateringPredictor.DEFAULT_PREDICTION_TYPE_ID)
        self.assertGreater(result["hours_remaining"], 0)
        self.assertEqual(result["confidence"], 0.65)
        print("\n[PASS] Cold Start Test:", result)

    def test_active_drying_cycle_tier2(self):
        """With 3 days of drying telemetry, Tier 2 regression accurately forecasts depletion."""
        start_time = datetime.now() - timedelta(days=3)
        vessel_readings, zone_readings = generate_drying_cycle(
            start_time=start_time,
            days=3.0,
            initial_moisture=80.0,
            drying_rate_per_day=10.0,  # ~10% drop per day
            pot_size_inches=8,
            noise_std=0.5,
        )

        result = self.predictor.predict(
            vessel_id=self.vessel_id,
            vessel_readings=vessel_readings,
            plant_info=self.plant_info,
            vessel_info=self.vessel_info,
            zone_readings=zone_readings,
        )

        self.assertEqual(result["tier_used"], "TIER_2_REGRESSION")
        self.assertGreater(result["confidence"], 0.80)
        self.assertGreater(result["hours_remaining"], 20.0)
        self.assertLess(result["hours_remaining"], 80.0)
        print("\n[PASS] Active Drying Regression Test:", result)

    def test_watering_spike_detection(self):
        """Telemetry with a watering spike correctly resets to the newest drying cycle."""
        base_time = datetime.now() - timedelta(days=4)
        # Cycle 1: Drying from 50 to 20
        c1 = [
            {"recorded_at": (base_time + timedelta(hours=i)).isoformat(), "soil_moisture": 50 - i}
            for i in range(25)
        ]
        # Watering Event: Jumps to 85%
        water_time = base_time + timedelta(hours=26)
        c2 = [
            {"recorded_at": (water_time + timedelta(hours=i)).isoformat(), "soil_moisture": 85 - (i * 0.5)}
            for i in range(20)
        ]

        combined = c1 + c2
        result = self.predictor.predict(
            vessel_id=self.vessel_id,
            vessel_readings=combined,
            plant_info=self.plant_info,
            vessel_info=self.vessel_info,
        )

        self.assertEqual(result["tier_used"], "TIER_2_REGRESSION")
        self.assertGreater(result["hours_remaining"], 50.0)
        print("\n[PASS] Watering Spike Detection Test:", result)

    def test_immediate_water_needed(self):
        """When moisture is already below critical threshold, flags NEEDS_WATER_NOW."""
        now = datetime.now()
        readings = [
            {"recorded_at": (now - timedelta(hours=6)).isoformat(), "soil_moisture": 26},
            {"recorded_at": (now - timedelta(hours=3)).isoformat(), "soil_moisture": 24},
            {"recorded_at": now.isoformat(), "soil_moisture": 20},  # below min of 25
        ]

        result = self.predictor.predict(
            vessel_id=self.vessel_id,
            vessel_readings=readings,
            plant_info=self.plant_info,
            vessel_info=self.vessel_info,
        )

        self.assertEqual(result["status"], "NEEDS_WATER_NOW")
        self.assertEqual(result["hours_remaining"], 0.0)
        self.assertEqual(result["predicted_date"], str(now.date()))
        print("\n[PASS] Immediate Water Needed Test:", result)

    def test_zero_moisture_percent_preserved(self):
        """0% moisturePercent must not fall back to rawMoisture when 0 is falsy."""
        now = datetime.now()
        readings = [
            {"recorded_at": (now - timedelta(hours=6)).isoformat(), "moisturePercent": 15, "rawMoisture": 3020},
            {"recorded_at": (now - timedelta(hours=3)).isoformat(), "moisturePercent": 5, "rawMoisture": 3025},
            {"recorded_at": now.isoformat(), "moisturePercent": 0, "rawMoisture": 3029},
        ]

        result = self.predictor.predict(
            vessel_id=self.vessel_id,
            vessel_readings=readings,
            plant_info=self.plant_info,
            vessel_info=self.vessel_info,
        )

        self.assertEqual(result["status"], "NEEDS_WATER_NOW")
        self.assertEqual(result["hours_remaining"], 0.0)

    def test_mixed_timezone_timestamps_do_not_crash(self):
        """UTC 'Z' timestamps and naive timestamps sort and compute cleanly together."""
        now = datetime.utcnow()
        readings = [
            {"valTimestamp": (now - timedelta(hours=10)).isoformat() + "Z", "moisturePercent": 70},
            {"valTimestamp": (now - timedelta(hours=5)).isoformat(), "moisturePercent": 65},
            {"valTimestamp": now.isoformat() + "+00:00", "moisturePercent": 60},
        ]

        result = self.predictor.predict(
            vessel_id=self.vessel_id,
            vessel_readings=readings,
            plant_info=self.plant_info,
            vessel_info=self.vessel_info,
            zone_readings=[{"ambientTemperature": 22.0, "ambientHumidity": 50.0, "lux": 0.0}],
        )

        self.assertEqual(result["tier_used"], "TIER_2_REGRESSION")
        self.assertGreater(result["hours_remaining"], 0.0)

    def test_short_history_already_dry_needs_water_now(self):
        """Dry pots with sparse or short-span telemetry still flag NEEDS_WATER_NOW instead of OPTIMAL."""
        now = datetime.now()
        readings = [
            {"recorded_at": (now - timedelta(minutes=2)).isoformat(), "soil_moisture": 5},
            {"recorded_at": (now - timedelta(minutes=1)).isoformat(), "soil_moisture": 5},
            {"recorded_at": now.isoformat(), "soil_moisture": 5},
        ]

        result = self.predictor.predict(
            vessel_id=self.vessel_id,
            vessel_readings=readings,
            plant_info=self.plant_info,
            vessel_info=self.vessel_info,
        )

        self.assertEqual(result["status"], "NEEDS_WATER_NOW")
        self.assertEqual(result["hours_remaining"], 0.0)
        self.assertEqual(result["predicted_date"], str(now.date()))

    def test_manual_watering_log_overrides_older_dry_reading(self):
        """Marking a pot watered after its latest dry reading resets the countdown."""
        now = datetime.now()
        old_dry_readings = [
            {"recorded_at": (now - timedelta(hours=3)).isoformat(), "soil_moisture": 15}
        ]
        result = self.predictor.predict(
            vessel_id=self.vessel_id,
            vessel_readings=old_dry_readings,
            plant_info=self.plant_info,
            vessel_info=self.vessel_info,
            last_watered_at=(now - timedelta(minutes=2)).isoformat(),
        )
        self.assertEqual(result["status"], "OPTIMAL")
        self.assertGreater(result["hours_remaining"], 140.0)
        self.assertEqual(result["ml_engine"], "Botanical-WateringLog")

    def test_unpaired_vessel_counts_down_from_last_watered_at(self):
        """An unpaired pot watered 6.5 days ago with a 7-day benchmark warns WATER_SOON."""
        now = datetime.now()
        result = self.predictor.predict(
            vessel_id=self.vessel_id,
            vessel_readings=[],
            plant_info=self.plant_info,
            vessel_info=self.vessel_info,
            last_watered_at=(now - timedelta(days=6, hours=12)).isoformat(),
        )
        self.assertEqual(result["status"], "WATER_SOON")
        self.assertLessEqual(result["hours_remaining"], 24.0)

    def test_newer_dry_sensor_reading_overrides_older_watering_log(self):
        """Once a newer dry sensor reading arrives after manual watering, live telemetry wins."""
        now = datetime.now()
        result = self.predictor.predict(
            vessel_id=self.vessel_id,
            vessel_readings=[
                {"recorded_at": (now - timedelta(minutes=5)).isoformat(), "soil_moisture": 15}
            ],
            plant_info=self.plant_info,
            vessel_info=self.vessel_info,
            last_watered_at=(now - timedelta(days=5)).isoformat(),
        )
        self.assertEqual(result["status"], "NEEDS_WATER_NOW")
        self.assertEqual(result["hours_remaining"], 0.0)


if __name__ == "__main__":
    unittest.main()
