"""
Floracle AI Plant Health Advisor
Synthesizes user physical observations (e.g., yellow leaves, drafty window)
with real-time IoT sensor telemetry and botanical thresholds to generate
actionable care diagnostics.
Supports Google Gemini (Free Tier via Gemini 1.5 Flash), OpenAI, and an offline botanical fallback.
"""

import os
import json
import urllib.request
import urllib.error
from datetime import datetime

class PlantHealthAdvisor:
    def __init__(self):
        self.gemini_key = os.environ.get("GEMINI_API_KEY")
        self.openai_key = os.environ.get("OPENAI_API_KEY")

    def diagnose(self, plant_name, user_observation, sensor_summary, plant_limits=None):
        """
        Diagnoses plant health issues using Gemini (Free Tier), OpenAI, or botanical fallback.
        """
        limits = plant_limits or {
            "moisture_min": 25,
            "moisture_max": 70,
            "temp_min": 18.0,
            "temp_max": 28.0,
            "humidity_min": 40.0
        }

        # 1. Primary Free LLM: Google Gemini 1.5 Flash
        if self.gemini_key:
            try:
                return self._call_gemini(plant_name, user_observation, sensor_summary, limits)
            except Exception as e:
                print(f"[Advisor] Gemini call failed, falling back to botanical matrix: {e}")

        # 2. Secondary LLM: OpenAI
        if self.openai_key:
            try:
                return self._call_openai(plant_name, user_observation, sensor_summary, limits)
            except Exception as e:
                print(f"[Advisor] OpenAI call failed, falling back to botanical matrix: {e}")

        # 3. Deterministic botanical synthesis fallback (guaranteed offline reliability)
        return self._botanical_diagnostic_matrix(plant_name, user_observation, sensor_summary, limits)

    def _call_gemini(self, plant_name, observation, telemetry, limits):
        """
        Queries Google Gemini 1.5 Flash (Free tier) with structured JSON generation.
        """
        url = f"https://generativelanguage.googleapis.com/v1beta/models/gemini-1.5-flash:generateContent?key={self.gemini_key}"
        prompt = f"""You are an expert botanist and smart greenhouse advisor.
Analyze this plant health report and respond ONLY with a JSON object.

Plant: {plant_name}
User Observation: "{observation}"
Telemetry:
- Soil Moisture: {telemetry.get('moisture')}% (Ideal: {limits.get('moisture_min')}-{limits.get('moisture_max')}%)
- Temperature: {telemetry.get('temperature')}°C (Ideal: {limits.get('temp_min')}-{limits.get('temp_max')}°C)
- Humidity: {telemetry.get('humidity')}%
- Light (Lux): {telemetry.get('lux')}

JSON Response format:
{{
  "plant_name": "{plant_name}",
  "observation": "{observation}",
  "diagnosis": "Short 1-2 sentence diagnosis of what is wrong.",
  "root_causes": ["Cause 1", "Cause 2"],
  "action_items": ["Action 1", "Action 2"],
  "urgency": "LOW" | "MODERATE" | "HIGH" | "CRITICAL",
  "confidence": 0.95
}}
"""
        payload = {
            "contents": [{"parts": [{"text": prompt}]}],
            "generationConfig": {
                "responseMimeType": "application/json",
                "temperature": 0.2
            }
        }
        req = urllib.request.Request(
            url,
            data=json.dumps(payload).encode("utf-8"),
            headers={"Content-Type": "application/json"}
        )
        with urllib.request.urlopen(req, timeout=10) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            raw_text = data["candidates"][0]["content"]["parts"][0]["text"]
            result = json.loads(raw_text)
            result["diagnosed_at"] = datetime.now().isoformat()
            result["provider"] = "GEMINI_1_5_FLASH"
            return result

    def _call_openai(self, plant_name, observation, telemetry, limits):
        url = "https://api.openai.com/v1/chat/completions"
        prompt = f"""You are an expert botanist and smart greenhouse advisor.
Analyze this plant health report and respond ONLY with a JSON object.

Plant: {plant_name}
User Observation: "{observation}"
Telemetry:
- Soil Moisture: {telemetry.get('moisture')}% (Ideal: {limits.get('moisture_min')}-{limits.get('moisture_max')}%)
- Temperature: {telemetry.get('temperature')}°C (Ideal: {limits.get('temp_min')}-{limits.get('temp_max')}°C)
- Humidity: {telemetry.get('humidity')}%
- Light (Lux): {telemetry.get('lux')}

JSON Response format:
{{
  "plant_name": "{plant_name}",
  "observation": "{observation}",
  "diagnosis": "Short 1-2 sentence diagnosis of what is wrong.",
  "root_causes": ["Cause 1", "Cause 2"],
  "action_items": ["Action 1", "Action 2"],
  "urgency": "LOW" | "MODERATE" | "HIGH" | "CRITICAL",
  "confidence": 0.95
}}
"""
        payload = {
            "model": "gpt-4o-mini",
            "messages": [{"role": "user", "content": prompt}],
            "response_format": {"type": "json_object"},
            "temperature": 0.2
        }
        req = urllib.request.Request(
            url,
            data=json.dumps(payload).encode("utf-8"),
            headers={
                "Content-Type": "application/json",
                "Authorization": f"Bearer {self.openai_key}"
            }
        )
        with urllib.request.urlopen(req, timeout=8) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            content = data["choices"][0]["message"]["content"]
            result = json.loads(content)
            result["diagnosed_at"] = datetime.now().isoformat()
            result["provider"] = "OPENAI_GPT_4O_MINI"
            return result

    def _botanical_diagnostic_matrix(self, plant_name, observation, telemetry, limits):
        obs_lower = observation.lower()
        moisture = telemetry.get("moisture", 50)
        temp = telemetry.get("temperature", 22.0)
        humidity = telemetry.get("humidity", 50.0)
        lux = telemetry.get("lux", 5000.0)

        moisture_min = limits.get("moisture_min", 25)
        moisture_max = limits.get("moisture_max", 70)
        temp_min = limits.get("temp_min", 18.0)
        temp_max = limits.get("temp_max", 28.0)

        root_causes = []
        action_items = []
        urgency = "LOW"
        confidence = 0.88

        is_overwatered = moisture > moisture_max
        is_underwatered = moisture < moisture_min
        is_cold = temp < temp_min
        is_hot = temp > temp_max
        is_dry_air = humidity < limits.get("humidity_min", 40.0)

        if "yellow" in obs_lower:
            if is_cold and ("window" in obs_lower or "door" in obs_lower or "draft" in obs_lower):
                diagnosis = f"Cold draft stress on your {plant_name}."
                root_causes.append(f"Temperature is low ({temp:.1f}°C) and user observed drafts nearby.")
                action_items.append("Relocate pot at least 3-5 feet away from exterior doors or drafty window panes.")
                action_items.append("Allow soil to dry slightly as cold soil slows water uptake.")
                urgency = "MODERATE"
                confidence = 0.94
            elif is_overwatered:
                diagnosis = f"Overwatering & Root Zone Suffocation on your {plant_name}."
                root_causes.append(f"Soil moisture is high at {moisture}% (ideal max is {moisture_max}%).")
                action_items.append("Hold off on all watering until the top 2 inches dry out.")
                action_items.append("Ensure the drainage hole is unblocked and empty any saucer runoff.")
                urgency = "HIGH"
                confidence = 0.92
            elif is_underwatered:
                diagnosis = f"Dehydration chlorosis on your {plant_name}."
                root_causes.append(f"Soil moisture dropped to {moisture}% (below minimum {moisture_min}%).")
                action_items.append("Perform a thorough bottom-watering soak.")
                urgency = "MODERATE"
                confidence = 0.89
            else:
                diagnosis = f"Nutrient or natural lower leaf senescence on {plant_name}."
                action_items.append("Monitor upper leaves. If only bottom-most oldest leaves are affected, this may be natural aging.")
                action_items.append("Check for balanced diluted fertilizer on next scheduled watering.")

        elif "brown" in obs_lower or "crisp" in obs_lower:
            if is_dry_air:
                diagnosis = f"Low ambient humidity causing leaf tip necrosis on {plant_name}."
                root_causes.append(f"Ambient humidity is currently {humidity:.1f}%, below recommended {limits.get('humidity_min', 40)}%.")
                action_items.append("Place plant on a pebble humidity tray or run a nearby humidifier.")
                action_items.append("Keep away from dry heating vents and direct AC airflow.")
                urgency = "MODERATE"
                confidence = 0.91
            elif is_underwatered:
                diagnosis = f"Moisture deficit resulting in dry foliage on {plant_name}."
                root_causes.append(f"Soil moisture is critically low ({moisture}%).")
                action_items.append("Water deeply until water runs freely through drainage holes.")
                urgency = "HIGH"
            else:
                diagnosis = f"Possible tap water mineral buildup or sun scorch."
                action_items.append("Flush pot with filtered water to clear fertilizer salts.")

        elif "droop" in obs_lower or "wilt" in obs_lower:
            if is_underwatered:
                diagnosis = f"Turgor pressure loss due to underwatering on {plant_name}."
                root_causes.append(f"Soil moisture is at {moisture}% (threshold: {moisture_min}%).")
                action_items.append("Water plant immediately; leaves should perk back up within 6-12 hours.")
                urgency = "HIGH"
                confidence = 0.95
            elif is_overwatered:
                diagnosis = f"Root hypoxia (rot) warning on {plant_name}."
                root_causes.append(f"Plant is wilting despite high moisture ({moisture}%), indicating roots cannot breathe.")
                action_items.append("Stop watering immediately; inspect root system for darkened mushy roots.")
                urgency = "CRITICAL"
                confidence = 0.93
            else:
                diagnosis = f"Temporary acclimation or shock."
                action_items.append("Ensure consistent ambient temperature and avoid sudden relocations.")

        else:
            diagnosis = f"General health assessment for {plant_name} based on user log."
            if is_underwatered:
                action_items.append(f"Soil moisture is low ({moisture}%). Consider watering soon.")
            elif is_overwatered:
                action_items.append(f"Soil is quite saturated ({moisture}%). Avoid watering until it drops.")
            else:
                action_items.append("Current sensor readings are within healthy thresholds.")

        return {
            "plant_name": plant_name,
            "observation": observation,
            "diagnosis": diagnosis,
            "root_causes": root_causes if root_causes else ["Observation recorded during normal environmental range."],
            "action_items": action_items,
            "urgency": urgency,
            "confidence": confidence,
            "diagnosed_at": datetime.now().isoformat(),
            "provider": "BOTANICAL_RULE_MATRIX"
        }
