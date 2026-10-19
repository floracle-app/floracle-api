"""
Synthetic Telemetry Generator for Floracle ML Engine
Generates physically realistic multi-day drying cycles with diurnal solar/temperature cycles.
"""

from datetime import datetime, timedelta
import random
import math
from typing import List, Dict, Any, Tuple


def generate_drying_cycle(
    start_time: datetime,
    days: float = 6.0,
    interval_minutes: int = 60,
    initial_moisture: float = 85.0,
    drying_rate_per_day: float = 10.0,
    pot_size_inches: int = 8,
    noise_std: float = 1.0,
) -> Tuple[List[Dict[str, Any]], List[Dict[str, Any]]]:
    """
    Generates synthetic vessel readings and zone readings for testing.

    :return: (vessel_readings, zone_readings)
    """
    total_steps = int((days * 24 * 60) / interval_minutes)
    pot_factor = math.pow(8.0 / max(3.0, float(pot_size_inches)), 0.35)
    adjusted_hourly_rate = (drying_rate_per_day / 24.0) * pot_factor

    vessel_readings = []
    zone_readings = []

    current_moisture = initial_moisture
    dt = start_time

    for step in range(total_steps):
        hour_of_day = dt.hour + (dt.minute / 60.0)

        # Solar & diurnal temperature cycle (peak at 14:00 / 2 PM)
        solar_phase = math.sin((hour_of_day - 6.0) / 12.0 * math.pi) if 6.0 <= hour_of_day <= 18.0 else 0.0
        ambient_lux = max(0, int(solar_phase * 6500.0 + random.gauss(0, 50)))
        ambient_temp = round(20.0 + (solar_phase * 6.0) + random.gauss(0, 0.4), 1)
        ambient_humidity = round(55.0 - (solar_phase * 15.0) + random.gauss(0, 1.0), 1)

        # Transpiration effect during sunny daytime
        step_hours = interval_minutes / 60.0
        step_depletion = adjusted_hourly_rate * step_hours * (1.0 + (solar_phase * 0.4))
        current_moisture = max(5.0, current_moisture - step_depletion)

        # Add slight sensor noise
        measured_moisture = max(0, min(100, int(round(current_moisture + random.gauss(0, noise_std)))))
        soil_temp = round(ambient_temp - 1.5 + random.gauss(0, 0.2), 1)

        vessel_readings.append({
            "recorded_at": dt.isoformat(),
            "soil_moisture": measured_moisture,
            "soil_temp": soil_temp,
        })

        zone_readings.append({
            "recorded_at": dt.isoformat(),
            "air_temp": ambient_temp,
            "air_humidity": ambient_humidity,
            "light": ambient_lux,
        })

        dt += timedelta(minutes=interval_minutes)

    return vessel_readings, zone_readings
