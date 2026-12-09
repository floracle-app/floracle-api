"""
Floracle Plant Disease & Physiological Reaction Inference Engine
Combines Kaggle-trained ML classifiers with time-series sensor reaction analysis
and optional leaf photography inspection to identify probable plant diseases/disorders
and explain how the plant's sensor telemetry is reacting.
"""

import base64
import io
import math
import os
import threading
from datetime import datetime
from typing import Dict, Any, List, Optional

import joblib
import numpy as np
import pandas as pd

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
STRESS_MODEL_PATH = os.path.join(SCRIPT_DIR, "floracle_stress_model.joblib")
DISEASE_RISK_MODEL_PATH = os.path.join(SCRIPT_DIR, "floracle_disease_risk_model.joblib")
LEAF_MODEL_PATH = os.path.join(SCRIPT_DIR, "floracle_leaf_health_model.joblib")


def _compute_vpd(temp_c: float, humidity: float) -> float:
    svp = 0.61078 * math.exp((17.27 * temp_c) / (temp_c + 237.3))
    avp = svp * (humidity / 100.0)
    return max(0.1, svp - avp)


class PlantDiseasePredictor:
    """
    Multimodal Plant Disease & Stress Diagnostic Engine:
      1. Telemetry Stress Model (Healthy / Moderate Stress / High Stress)
      2. Pathogen & Fungal Disease Outbreak Model (temperature / humidity / moisture risk)
      3. Time-Series Reaction Analyzer (models how diseased plants alter moisture uptake curves)
      4. Visual Leaf Health CNN Classifier (MobileNetV3-Small embeddings + LogisticRegression head)
    """

    def __init__(self):
        self._lock = threading.RLock()
        self.stress_model = None
        self.disease_risk_model = None
        self.leaf_health_model = None
        self._vision_backbone = None
        self._vision_preprocess = None
        self._vision_device = None
        self.reload_models()

    def reload_models(self) -> Dict[str, bool]:
        with self._lock:
            self.stress_model = self._safe_load(STRESS_MODEL_PATH)
            self.disease_risk_model = self._safe_load(DISEASE_RISK_MODEL_PATH)
            self.leaf_health_model = self._safe_load(LEAF_MODEL_PATH)
            return {
                "stress_model_loaded": self.stress_model is not None,
                "disease_risk_model_loaded": self.disease_risk_model is not None,
                "leaf_vision_model_loaded": self.leaf_health_model is not None,
            }

    @staticmethod
    def _safe_load(path: str):
        if os.path.exists(path):
            try:
                return joblib.load(path)
            except Exception as e:
                print(f"[PlantDiseasePredictor] Could not load {path}: {e}")
        return None

    def _ensure_vision_backbone(self):
        if self._vision_backbone is not None:
            return
        with self._lock:
            if self._vision_backbone is not None:
                return
            import torch
            from torchvision.models import mobilenet_v3_small, MobileNet_V3_Small_Weights

            weights = MobileNet_V3_Small_Weights.DEFAULT
            backbone = mobilenet_v3_small(weights=weights)
            backbone.classifier[3] = torch.nn.Identity()
            backbone.eval()
            device = torch.device("mps" if torch.backends.mps.is_available() else "cpu")
            self._vision_backbone = backbone.to(device)
            self._vision_preprocess = weights.transforms()
            self._vision_device = device

    def predict_leaf_image(self, image_bytes: bytes) -> Dict[str, Any]:
        """Classifies a plant leaf photo into Healthy vs Unhealthy/Diseased with probability."""
        if self.leaf_health_model is None:
            return {"available": False, "reason": "Leaf vision model not loaded"}

        try:
            import torch
            from PIL import Image

            self._ensure_vision_backbone()
            with Image.open(io.BytesIO(image_bytes)) as im:
                tensor = self._vision_preprocess(im.convert("RGB")).unsqueeze(0).to(self._vision_device)

            with torch.no_grad():
                emb = self._vision_backbone(tensor).cpu().numpy()

            with self._lock:
                probs = self.leaf_health_model.predict_proba(emb)[0]
                classes = list(self.leaf_health_model.classes_)

            idx_unhealthy = classes.index(1) if 1 in classes else 1
            unhealthy_prob = float(probs[idx_unhealthy])
            is_unhealthy = unhealthy_prob >= 0.5

            return {
                "available": True,
                "label": "UNHEALTHY_OR_DISEASED" if is_unhealthy else "HEALTHY",
                "unhealthy_probability": round(unhealthy_prob, 4),
                "healthy_probability": round(1.0 - unhealthy_prob, 4),
                "confidence": round(max(unhealthy_prob, 1.0 - unhealthy_prob), 4),
                "engine": "MobileNetV3-Small + HouseplantClassifier",
            }
        except Exception as e:
            return {"available": False, "error": str(e)}

    def analyze_telemetry_reactions(
        self,
        vessel_readings: Optional[List[Dict[str, Any]]],
        plant_limits: Optional[Dict[str, Any]],
        ambient_temp: float,
        ambient_humidity: float,
    ) -> Dict[str, Any]:
        """
        Analyzes how plant telemetry behaves over time ("how a diseased/stressed plant reacts"):
          - Waterlogging uptake stagnation (Root Rot indicator)
          - Abnormally rapid dehydration drop
          - Sustained warm-humid fungal exposure
          - High-VPD mite/desiccation exposure
        """
        limits = plant_limits or {}
        m_min = float(limits.get("moisture_min", 25))
        m_max = float(limits.get("moisture_max", 70))

        points = []
        for r in (vessel_readings or []):
            ts_raw = r.get("recorded_at") or r.get("valTimestamp") or r.get("val_timestamp") or r.get("timestamp")
            m_raw = r.get("soil_moisture")
            if m_raw is None:
                m_raw = r.get("moisturePercent")
            if m_raw is None:
                m_raw = r.get("moisture_percent")
            if ts_raw is None or m_raw is None:
                continue
            try:
                dt = pd.to_datetime(ts_raw).to_pydatetime().replace(tzinfo=None)
                m = float(m_raw)
                if 0.0 <= m <= 100.0:
                    points.append((dt, m))
            except Exception:
                continue

        points.sort(key=lambda x: x[0])

        slope_pct_per_hr = None
        saturation_ratio = 0.0
        dry_ratio = 0.0
        span_hours = 0.0
        reaction_flags = []

        if len(points) >= 3:
            t0 = points[0][0]
            span_hours = max(0.0, (points[-1][0] - t0).total_seconds() / 3600.0)
            xs = np.array([(p[0] - t0).total_seconds() / 3600.0 for p in points])
            ys = np.array([p[1] for p in points])

            saturation_ratio = float(np.mean(ys > m_max))
            dry_ratio = float(np.mean(ys < m_min))

            # Analyze only trailing post-watering segment for active uptake slope
            last_peak = 0
            for i in range(1, len(ys)):
                if ys[i] - ys[i - 1] >= 12.0:
                    last_peak = i
            xs_seg = xs[last_peak:]
            ys_seg = ys[last_peak:]
            if len(xs_seg) >= 3 and (xs_seg[-1] - xs_seg[0]) >= 3.0:
                xm, ym = float(np.mean(xs_seg)), float(np.mean(ys_seg))
                denom = float(np.sum((xs_seg - xm) ** 2))
                if denom > 1e-6:
                    slope_pct_per_hr = round(float(np.sum((xs_seg - xm) * (ys_seg - ym)) / denom), 4)

            # Diseased root system stops drinking -> moisture stays high & slope stagnates near 0
            if saturation_ratio >= 0.5 and (slope_pct_per_hr is None or slope_pct_per_hr > -0.08):
                reaction_flags.append("WATER_UPTAKE_STAGNATION")
            if slope_pct_per_hr is not None and slope_pct_per_hr < -2.2:
                reaction_flags.append("RAPID_DEHYDRATION_DROP")
            if dry_ratio >= 0.5:
                reaction_flags.append("PROLONGED_DROUGHT_EXPOSURE")

        vpd = _compute_vpd(ambient_temp, ambient_humidity)
        if ambient_humidity >= 68.0:
            reaction_flags.append("HIGH_HUMIDITY_FUNGAL_WINDOW")
        if vpd >= 1.5 and ambient_humidity <= 40.0:
            reaction_flags.append("ARID_HIGH_VPD_PEST_WINDOW")

        return {
            "telemetry_points_analyzed": len(points),
            "span_hours": round(span_hours, 2),
            "active_depletion_slope_pct_hr": slope_pct_per_hr,
            "saturation_ratio": round(saturation_ratio, 3),
            "dry_ratio": round(dry_ratio, 3),
            "vpd_kpa": round(vpd, 3),
            "reaction_flags": reaction_flags,
        }

    def predict_disease_and_stress(
        self,
        plant_name: str,
        sensor_summary: Dict[str, Any],
        plant_limits: Optional[Dict[str, Any]] = None,
        user_observation: str = "",
        vessel_readings: Optional[List[Dict[str, Any]]] = None,
        image_bytes: Optional[bytes] = None,
        image_base64: Optional[str] = None,
    ) -> Dict[str, Any]:
        """
        Runs Kaggle-trained ML stress & disease risk classification combined with time-series
        sensor reaction indicators, leaf image classification (when supplied), and symptom parsing.
        """
        limits = plant_limits or {
            "moisture_min": 25,
            "moisture_max": 70,
            "temp_min": 18.0,
            "temp_max": 28.0,
            "humidity_min": 40.0,
        }

        moisture = float(sensor_summary.get("moisture") if sensor_summary.get("moisture") is not None else 50.0)
        amb_temp = float(sensor_summary.get("temperature") if sensor_summary.get("temperature") is not None else 22.0)
        soil_temp = float(sensor_summary.get("soil_temp") if sensor_summary.get("soil_temp") is not None else (amb_temp - 1.2))
        humidity = float(sensor_summary.get("humidity") if sensor_summary.get("humidity") is not None else 50.0)
        lux = float(sensor_summary.get("lux") if sensor_summary.get("lux") is not None else 3000.0)
        vpd = _compute_vpd(amb_temp, humidity)
        log_lux = math.log10(max(1.0, lux))

        # 1. Telemetry Plant Stress ML Model
        stress_result = {"available": False, "predicted_status": "Unknown", "probabilities": {}}
        if self.stress_model is not None:
            X_stress = pd.DataFrame([{
                "soil_moisture_pct": moisture,
                "ambient_temp_c": amb_temp,
                "soil_temp_c": soil_temp,
                "ambient_humidity": humidity,
                "vpd": vpd,
                "log_lux": log_lux,
                "temp_diff_c": amb_temp - soil_temp,
            }])
            with self._lock:
                s_label = str(self.stress_model.predict(X_stress)[0])
                s_probs = self.stress_model.predict_proba(X_stress)[0]
                s_classes = [str(c) for c in self.stress_model.classes_]
            stress_result = {
                "available": True,
                "predicted_status": s_label,
                "probabilities": {c: round(float(p), 4) for c, p in zip(s_classes, s_probs)},
            }

        # 2. Environmental Pathogen/Disease Outbreak Risk ML Model
        disease_risk_prob = 0.20
        risk_available = False
        if self.disease_risk_model is not None:
            X_risk = pd.DataFrame([{
                "ambient_temp_c": amb_temp,
                "ambient_humidity": humidity,
                "soil_moisture_pct": moisture,
                "vpd": vpd,
            }])
            with self._lock:
                probs = self.disease_risk_model.predict_proba(X_risk)[0]
                classes = list(self.disease_risk_model.classes_)
            idx_1 = classes.index(1) if 1 in classes else 1
            disease_risk_prob = float(probs[idx_1])
            risk_available = True

        # 3. Optional Visual Leaf Health Vision Inference
        vision_result: Dict[str, Any] = {"available": False}
        if image_bytes is None and image_base64:
            try:
                raw_b64 = image_base64.split(",", 1)[-1]
                image_bytes = base64.b64decode(raw_b64)
            except Exception as e:
                vision_result = {"available": False, "error": f"Invalid base64 image: {e}"}
        if image_bytes:
            vision_result = self.predict_leaf_image(image_bytes)

        # 4. Time-Series Sensor Reaction Analysis
        reactions = self.analyze_telemetry_reactions(vessel_readings, limits, amb_temp, humidity)
        flags = set(reactions["reaction_flags"])

        # 5. Synthesize Ranked Botanical Diseases & Disorders
        obs = (user_observation or "").lower()
        m_min = float(limits.get("moisture_min", 25))
        m_max = float(limits.get("moisture_max", 70))
        t_min = float(limits.get("temp_min", 18.0))
        h_min = float(limits.get("humidity_min", 40.0))

        conditions: List[Dict[str, Any]] = []

        # Root Rot (Pythium / Phytophthora)
        rot_score = 0.0
        if moisture > m_max:
            rot_score += 0.45
        if "WATER_UPTAKE_STAGNATION" in flags:
            rot_score += 0.25
        if any(k in obs for k in ("wilt", "droop", "mush", "rot", "yellow", "soggy", "odor")):
            rot_score += 0.30 if moisture > m_max else 0.15
        if rot_score >= 0.45:
            conditions.append({
                "condition": "Root Rot Risk (Pythium / Overwatering Hypoxia)",
                "category": "Fungal / Root Pathology",
                "probability": round(min(0.97, rot_score), 3),
                "expected_sensor_reaction": "Soil stays saturated (> moisture max) while depletion slope stalls near 0%/hr because necrotic roots cannot absorb water.",
                "recommended_actions": [
                    "Stop watering immediately and allow top 2-3 inches of soil to dry.",
                    "Inspect lower roots for dark/mushy tissue and trim rotted sections with sterile shears.",
                    "Ensure pot drainage holes are clear and increase airflow around the base.",
                ],
            })

        # Fungal Leaf Spot / Powdery Mildew
        fungal_score = disease_risk_prob * 0.55
        if humidity >= 68.0 or "HIGH_HUMIDITY_FUNGAL_WINDOW" in flags:
            fungal_score += 0.25
        if any(k in obs for k in ("spot", "mildew", "white", "powder", "mold", "fungus", "black", "necrosis")):
            fungal_score += 0.35
        if vision_result.get("available") and vision_result.get("label") == "UNHEALTHY_OR_DISEASED":
            fungal_score += 0.20 * float(vision_result.get("unhealthy_probability", 0.5))
        if fungal_score >= 0.48:
            conditions.append({
                "condition": "Fungal Leaf Spot / Powdery Mildew",
                "category": "Foliar Fungal Infection",
                "probability": round(min(0.95, fungal_score), 3),
                "expected_sensor_reaction": "High ambient humidity (>68%) with stagnant airflow traps leaf-surface moisture, enabling fungal spore germination.",
                "recommended_actions": [
                    "Isolate from nearby plants and prune heavily spotted leaves (do not compost).",
                    "Avoid misting foliage; water strictly at soil level in the morning.",
                    "Improve air circulation with a gentle fan to lower leaf-surface humidity.",
                ],
            })

        # Spider Mites / Arid Sap-Sucking Pests
        pest_score = 0.0
        if humidity < h_min or "ARID_HIGH_VPD_PEST_WINDOW" in flags:
            pest_score += 0.35
        if any(k in obs for k in ("web", "mite", "pest", "aphid", "bug", "gnat", "stippl", "sticky", "brown", "crisp")):
            pest_score += 0.45
        if pest_score >= 0.45:
            conditions.append({
                "condition": "Spider Mites / Dry-Air Pest & Tip Necrosis",
                "category": "Pest / VPD Stress",
                "probability": round(min(0.94, pest_score), 3),
                "expected_sensor_reaction": "Dry air (low humidity, VPD > 1.5 kPa) accelerates leaf transpiration while weakening epidermis defenses against mites.",
                "recommended_actions": [
                    "Inspect leaf undersides for fine webbing or stippled dots and wipe leaves with diluted insecticidal soap/neem oil.",
                    "Raise ambient humidity above 45% using a humidifier or pebble tray.",
                    "Keep away from forced-air heating or AC vents.",
                ],
            })

        # Dehydration / Turgor Collapse
        dry_score = 0.0
        if moisture < m_min:
            dry_score += 0.65
        if "PROLONGED_DROUGHT_EXPOSURE" in flags or "RAPID_DEHYDRATION_DROP" in flags:
            dry_score += 0.20
        if any(k in obs for k in ("droop", "wilt", "dry", "crisp", "curl", "yellow")):
            dry_score += 0.20
        if dry_score >= 0.50:
            conditions.append({
                "condition": "Dehydration Stress / Turgor Pressure Collapse",
                "category": "Moisture Deficit",
                "probability": round(min(0.96, dry_score), 3),
                "expected_sensor_reaction": "Soil moisture falls below species minimum while transpiration demand exceeds root uptake.",
                "recommended_actions": [
                    "Perform a thorough soak until water drains freely from the bottom.",
                    "Verify sensor placement near the center of the root ball rather than against dry pot edges.",
                ],
            })

        # Cold Draft Shock
        if amb_temp < t_min or (any(k in obs for k in ("draft", "window", "door", "cold")) and amb_temp < t_min + 2.0):
            conditions.append({
                "condition": "Cold Draft / Thermal Shock",
                "category": "Abiotic Climate Stress",
                "probability": 0.90,
                "expected_sensor_reaction": "Sharp drops in ambient/soil temperature slow root hydraulic conductivity, triggering lower-leaf yellowing.",
                "recommended_actions": [
                    "Move the pot 3-5 feet away from cold window glass, exterior doors, or AC drafts.",
                    "Allow soil to dry slightly between waterings while temperatures are cool.",
                ],
            })

        conditions.sort(key=lambda c: c["probability"], reverse=True)

        # Combine ML disease probability with visual & physiological factors for an overall 0-100 risk index
        base_risk = disease_risk_prob * 100.0
        if stress_result.get("predicted_status") == "High Stress":
            base_risk = max(base_risk, 68.0)
        elif stress_result.get("predicted_status") == "Moderate Stress":
            base_risk = max(base_risk, 42.0)
        if vision_result.get("available") and vision_result.get("label") == "UNHEALTHY_OR_DISEASED":
            base_risk = max(base_risk, float(vision_result["unhealthy_probability"]) * 100.0)
        if conditions:
            base_risk = max(base_risk, conditions[0]["probability"] * 100.0)

        risk_score = round(min(99.0, max(5.0, base_risk)), 1)
        overall_health = (
            "HEALTHY" if risk_score < 40.0 and not conditions
            else ("MODERATE_RISK" if risk_score < 70.0 else "HIGH_DISEASE_OR_STRESS_RISK")
        )

        return {
            "plant_name": plant_name,
            "overall_health_assessment": overall_health,
            "disease_risk_score_pct": risk_score,
            "kaggle_stress_ml": stress_result,
            "kaggle_pathogen_risk_ml": {
                "available": risk_available,
                "outbreak_probability": round(disease_risk_prob, 4),
            },
            "leaf_vision_ml": vision_result,
            "telemetry_reactions": reactions,
            "probable_conditions": conditions,
            "evaluated_at": datetime.now().isoformat(),
        }
