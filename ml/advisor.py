"""
Floracle AI Plant Health Advisor & Disease Synthesizer
Synthesizes Kaggle-trained plant stress & disease risk ML models, active time-series
sensor reaction patterns, optional leaf photos (MobileNetV3-Small), user physical
observations, and optional Gemini/OpenAI LLM advice into structured diagnostics.
"""

import os
import json
import urllib.request
import urllib.error
from datetime import datetime
from typing import Optional, List, Dict, Any

try:
    from disease_predictor import PlantDiseasePredictor
    HAS_DISEASE_PREDICTOR = True
except ImportError:
    HAS_DISEASE_PREDICTOR = False


class PlantHealthAdvisor:
    def __init__(self):
        self.gemini_key = os.environ.get("GEMINI_API_KEY")
        self.openai_key = os.environ.get("OPENAI_API_KEY")
        self.disease_predictor = PlantDiseasePredictor() if HAS_DISEASE_PREDICTOR else None

    def reload_models(self):
        if self.disease_predictor is not None:
            return self.disease_predictor.reload_models()
        return {}

    def diagnose(
        self,
        plant_name: str,
        user_observation: str,
        sensor_summary: Dict[str, Any],
        plant_limits: Optional[Dict[str, Any]] = None,
        vessel_readings: Optional[List[Dict[str, Any]]] = None,
        image_bytes: Optional[bytes] = None,
        image_base64: Optional[str] = None,
    ) -> Dict[str, Any]:
        """
        Diagnoses plant health issues and potential diseases by combining:
          1. Kaggle-trained ML stress + pathogen risk + leaf vision models
          2. Gemini / OpenAI LLM or offline deterministic botanical diagnostic matrix
        """
        limits = plant_limits or {
            "moisture_min": 25,
            "moisture_max": 70,
            "temp_min": 18.0,
            "temp_max": 28.0,
            "humidity_min": 40.0
        }

        ml_assessment = None
        if self.disease_predictor is not None:
            try:
                ml_assessment = self.disease_predictor.predict_disease_and_stress(
                    plant_name=plant_name,
                    sensor_summary=sensor_summary,
                    plant_limits=limits,
                    user_observation=user_observation,
                    vessel_readings=vessel_readings,
                    image_bytes=image_bytes,
                    image_base64=image_base64,
                )
            except Exception as e:
                print(f"[Advisor] Disease ML evaluation fallback: {e}")

        # 1. Primary LLM (Gemini)
        result = None
        if self.gemini_key:
            try:
                result = self._call_gemini(plant_name, user_observation, sensor_summary, limits, ml_assessment)
            except Exception as e:
                print(f"[Advisor] Gemini call failed, falling back: {e}")

        # 2. Secondary LLM (OpenAI)
        if result is None and self.openai_key:
            try:
                result = self._call_openai(plant_name, user_observation, sensor_summary, limits, ml_assessment)
            except Exception as e:
                print(f"[Advisor] OpenAI call failed, falling back: {e}")

        # 3. Deterministic Botanical Matrix + Kaggle Disease ML
        if result is None:
            result = self._botanical_diagnostic_matrix(plant_name, user_observation, sensor_summary, limits, ml_assessment)

        if ml_assessment is not None:
            result["disease_ml_assessment"] = ml_assessment

        return result

    def _build_llm_prompt(self, plant_name, observation, telemetry, limits, ml_assessment):
        ml_context = ""
        if ml_assessment:
            conds = ", ".join([f"{c['condition']} ({c['probability']*100:.0f}%)" for c in ml_assessment.get("probable_conditions", [])[:2]])
            ml_context = f"""
Kaggle ML Pre-Screening:
- Telemetry Stress Model: {ml_assessment.get('kaggle_stress_ml', {}).get('predicted_status')}
- Pathogen Outbreak Risk Score: {ml_assessment.get('disease_risk_score_pct')}%
- Telemetry Reaction Flags: {ml_assessment.get('telemetry_reactions', {}).get('reaction_flags')}
- Leaf Vision Model: {ml_assessment.get('leaf_vision_ml', {}).get('label', 'Not provided')}
- Top Candidate Conditions: {conds or 'None detected'}
"""
        return f"""You are an expert botanist and smart greenhouse pathologist.
Analyze this plant health report and respond ONLY with a JSON object.

Plant: {plant_name}
User Observation: "{observation}"
Telemetry:
- Soil Moisture: {telemetry.get('moisture')}% (Ideal: {limits.get('moisture_min')}-{limits.get('moisture_max')}%)
- Temperature: {telemetry.get('temperature')}°C (Ideal: {limits.get('temp_min')}-{limits.get('temp_max')}°C)
- Humidity: {telemetry.get('humidity')}%
- Light (Lux): {telemetry.get('lux')}
{ml_context}
JSON Response format:
{{
  "plant_name": "{plant_name}",
  "observation": "{observation}",
  "diagnosis": "Short 1-2 sentence diagnosis identifying likely stress or disease.",
  "root_causes": ["Cause 1", "Cause 2"],
  "action_items": ["Action 1", "Action 2"],
  "urgency": "LOW" | "MODERATE" | "HIGH" | "CRITICAL",
  "confidence": 0.95
}}
"""

    def _call_gemini(self, plant_name, observation, telemetry, limits, ml_assessment=None):
        url = f"https://generativelanguage.googleapis.com/v1beta/models/gemini-1.5-flash:generateContent?key={self.gemini_key}"
        prompt = self._build_llm_prompt(plant_name, observation, telemetry, limits, ml_assessment)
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
            result["provider"] = "GEMINI_1_5_FLASH+KAGGLE_ML"
            return result

    def _call_openai(self, plant_name, observation, telemetry, limits, ml_assessment=None):
        url = "https://api.openai.com/v1/chat/completions"
        prompt = self._build_llm_prompt(plant_name, observation, telemetry, limits, ml_assessment)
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
            result["provider"] = "OPENAI_GPT_4O_MINI+KAGGLE_ML"
            return result

    def _botanical_diagnostic_matrix(self, plant_name, observation, telemetry, limits, ml_assessment=None):
        obs_lower = (observation or "").lower()
        moisture = telemetry.get("moisture", 50)
        temp = telemetry.get("temperature", 22.0)
        humidity = telemetry.get("humidity", 50.0)

        moisture_min = limits.get("moisture_min", 25)
        moisture_max = limits.get("moisture_max", 70)
        temp_min = limits.get("temp_min", 18.0)

        root_causes = []
        action_items = []
        urgency = "LOW"
        confidence = 0.88

        is_overwatered = moisture > moisture_max
        is_underwatered = moisture < moisture_min
        is_cold = temp < temp_min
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
            # Synthesize directly from Kaggle Disease & Stress ML when no keyword rule matched
            top_conds = (ml_assessment or {}).get("probable_conditions", [])
            vision = (ml_assessment or {}).get("leaf_vision_ml", {})
            if top_conds:
                top = top_conds[0]
                diagnosis = f"{top['condition']} detected for {plant_name} (risk confidence {top['probability']*100:.0f}%)."
                root_causes.append(top["expected_sensor_reaction"])
                action_items.extend(top["recommended_actions"])
                urgency = "HIGH" if top["probability"] >= 0.7 else "MODERATE"
                confidence = float(top["probability"])
            elif vision.get("available") and vision.get("label") == "UNHEALTHY_OR_DISEASED":
                diagnosis = f"Visual leaf analysis flagged signs of disease/stress on {plant_name}."
                root_causes.append(f"Leaf vision classifier confidence: {vision.get('confidence', 0.8)*100:.0f}% unhealthy.")
                action_items.append("Inspect leaves for spots, pests, or discoloration and verify soil drainage.")
                urgency = "MODERATE"
                confidence = float(vision.get("confidence", 0.85))
            else:
                diagnosis = f"General health assessment for {plant_name} based on sensor & disease risk telemetry."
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
            "provider": "KAGGLE_DISEASE_ML+BOTANICAL_MATRIX",
        }
