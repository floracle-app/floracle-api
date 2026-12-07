"""
Floracle ML & AI Advisor Microservice
Lightweight REST API service serving:
  - Scikit-Learn Predictive Watering Engine (/predict, /simulate)
  - Real-world IoT Sensor Sample Calibration (/calibrate/sensor-sample)
  - Automated Monthly Retraining & Hot Reload (/retrain, /retrain/status, /model/metadata)
  - Plant Disease, Telemetry Stress & Leaf Vision Advisor (/diagnose, /advisor, /disease/metadata)
Runs on port 8082.
"""

from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler
import json
import os
import sys
import threading
from datetime import datetime, timedelta
from predictor import WateringPredictor, _first_not_none
from synthetic_data import generate_drying_cycle
from advisor import PlantHealthAdvisor
from retrain_pipeline import (
    run_monthly_retraining,
    should_retrain_for_new_month,
    load_metadata,
    load_retraining_history,
)

try:
    from data_cleaner import SensorDataCleaner
    cleaner = SensorDataCleaner()
except ImportError:
    cleaner = None

PORT = 8082
SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
predictor = WateringPredictor()
advisor = PlantHealthAdvisor()


class PredictionRequestHandler(BaseHTTPRequestHandler):

    def _set_headers(self, status=200):
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        self.end_headers()

    def do_OPTIONS(self):
        self._set_headers(200)

    def _read_json_body(self):
        """Reads and parses a JSON request body supporting Content-Length and chunked transfer encoding."""
        transfer_encoding = (self.headers.get("Transfer-Encoding") or "").lower()
        if "chunked" in transfer_encoding:
            chunks = []
            while True:
                size_line = self.rfile.readline().strip()
                if not size_line:
                    break
                chunk_size = int(size_line.split(b";", 1)[0], 16)
                if chunk_size == 0:
                    while self.rfile.readline() not in (b"", b"\r\n", b"\n"):
                        pass
                    break
                chunks.append(self.rfile.read(chunk_size))
                self.rfile.read(2)
            body = b"".join(chunks).decode("utf-8")
        else:
            content_length = int(self.headers.get("Content-Length", 0))
            body = self.rfile.read(content_length).decode("utf-8")
        return json.loads(body) if body else {}

    def _send_json(self, status: int, payload: dict):
        self._set_headers(status)
        self.wfile.write(json.dumps(payload, indent=2).encode("utf-8"))

    def do_GET(self):
        if self.path == "/health":
            dp = advisor.disease_predictor
            self._send_json(200, {
                "status": "UP",
                "service": "floracle-ml",
                "sklearn_model_loaded": predictor.sklearn_model is not None,
                "disease_stress_model_loaded": dp is not None and dp.stress_model is not None,
                "disease_risk_model_loaded": dp is not None and dp.disease_risk_model is not None,
                "leaf_vision_model_loaded": dp is not None and dp.leaf_health_model is not None,
                "model_version": load_metadata().get("model_version"),
                "timestamp": datetime.now().isoformat(),
            })

        elif self.path in ["/model/metadata", "/metadata"]:
            meta = load_metadata()
            if meta:
                self._send_json(200, meta)
            else:
                self._send_json(404, {"error": "Metadata not found"})

        elif self.path == "/disease/metadata":
            dpath = os.path.join(SCRIPT_DIR, "disease_model_metadata.json")
            if os.path.exists(dpath):
                with open(dpath, "r") as f:
                    self._send_json(200, json.load(f))
            else:
                self._send_json(404, {"error": "Disease model metadata not found"})

        elif self.path == "/retrain/status":
            self._send_json(200, {
                "current_model": load_metadata(),
                "monthly_retrain_due": should_retrain_for_new_month(),
                "retraining_history": load_retraining_history()[-12:],
            })

        elif self.path.startswith("/simulate/"):
            parts = self.path.strip("/").split("/")
            pot_size = int(parts[1]) if len(parts) > 1 and parts[1].isdigit() else 8
            days = float(parts[2]) if len(parts) > 2 else 3.0

            v_readings, z_readings = generate_drying_cycle(
                start_time=datetime.now() - timedelta(days=days),
                days=days,
                pot_size_inches=pot_size,
            )
            result = predictor.predict(
                vessel_id="simulated-vessel-001",
                vessel_readings=v_readings,
                plant_info={"moisture_min": 25, "moisture_max": 80, "watering_benchmark_days": 7},
                vessel_info={"vessel_size": pot_size, "soil_type": "Potting Mix"},
                zone_readings=z_readings,
            )
            self._send_json(200, result)
        else:
            self._send_json(404, {"error": "Endpoint not found"})

    def do_POST(self):
        if self.path == "/predict":
            try:
                payload = self._read_json_body()
                result = predictor.predict(
                    vessel_id=payload.get("vessel_id", "unknown-vessel"),
                    vessel_readings=payload.get("vessel_readings", []),
                    plant_info=payload.get("plant_info", {}),
                    vessel_info=payload.get("vessel_info", {}),
                    zone_readings=payload.get("zone_readings", []),
                    last_watered_at=payload.get("last_watered_at"),
                )
                self._send_json(200, result)
            except Exception as e:
                self._send_json(400, {"error": str(e)})

        elif self.path == "/retrain":
            try:
                payload = self._read_json_body()
                force = bool(payload.get("force", True))
                lookback_days = payload.get("lookback_days")
                export_from_db = bool(payload.get("export_from_db", True))
                trigger_source = str(payload.get("trigger_source", "api"))

                result = run_monthly_retraining(
                    lookback_days=int(lookback_days) if lookback_days else None,
                    force=force,
                    export_from_db=export_from_db,
                    trigger_source=trigger_source,
                )
                if result.get("status") == "PROMOTED":
                    reloaded = predictor.reload_model()
                    result["hot_reloaded"] = reloaded
                status_code = 200 if result.get("status") in ("PROMOTED", "SKIPPED_NOT_DUE") else 409
                if result.get("status") == "FAILED_KEPT_PREVIOUS":
                    status_code = 500
                self._send_json(status_code, result)
            except Exception as e:
                self._send_json(500, {"error": str(e)})

        elif self.path in ["/calibrate/sensor-sample", "/calibrate"]:
            """
            Accepts real sensor telemetry sample (e.g. from Katie's hardware) to calibrate
            and test sensor data cleaning and prediction.
            """
            try:
                payload = self._read_json_body()
                samples = payload.get("samples", [])
                pot_size = payload.get("pot_size_inches", 8)
                moisture_min = payload.get("moisture_min", 25)

                cleaned_samples = []
                for s in samples:
                    raw_moist = _first_not_none(s, "rawMoisture", "soil_moisture_raw", "raw_moisture")
                    pct_moist = _first_not_none(s, "moisturePercent", "soil_moisture", "moisture_percent")

                    if pct_moist is None and raw_moist is not None and cleaner:
                        pct_moist = cleaner.raw_adc_to_percent(float(raw_moist))

                    cleaned_samples.append({
                        "recorded_at": _first_not_none(s, "recorded_at", "valTimestamp", "val_timestamp") or datetime.now().isoformat(),
                        "soil_moisture": 50.0 if pct_moist is None else pct_moist,
                        "raw_adc": raw_moist
                    })

                prediction = predictor.predict(
                    vessel_id="hardware-calibrated-sample",
                    vessel_readings=cleaned_samples,
                    plant_info={"moisture_min": moisture_min, "moisture_max": 80, "watering_benchmark_days": 7},
                    vessel_info={"vessel_size": pot_size, "soil_type": "Standard Mix"}
                )

                self._send_json(200, {
                    "calibration_status": "CALIBRATED_CLEAN",
                    "sample_count": len(cleaned_samples),
                    "latest_cleaned_moisture_pct": cleaned_samples[-1]["soil_moisture"] if cleaned_samples else None,
                    "prediction": prediction
                })
            except Exception as e:
                self._send_json(400, {"error": str(e)})

        elif self.path in ["/diagnose", "/advisor", "/diagnose/image"]:
            try:
                payload = self._read_json_body()
                diagnosis = advisor.diagnose(
                    plant_name=payload.get("plant_name", "Houseplant"),
                    user_observation=payload.get("observation", ""),
                    sensor_summary=payload.get("sensor_summary", {}),
                    plant_limits=payload.get("plant_limits", {}),
                    vessel_readings=payload.get("vessel_readings"),
                    image_base64=payload.get("image_base64"),
                )
                self._send_json(200, diagnosis)
            except Exception as e:
                self._send_json(400, {"error": str(e)})
        else:
            self._send_json(404, {"error": "Endpoint not found"})


def _monthly_catchup_loop(stop_event: threading.Event, interval_seconds: int = 86400):
    """Lightweight standalone scheduler loop that checks once a day if a new month retrain is due."""
    while not stop_event.wait(interval_seconds):
        try:
            if should_retrain_for_new_month():
                print("[Floracle ML Scheduler] Monthly retrain window reached; running automated retrain...")
                res = run_monthly_retraining(force=False, trigger_source="python_monthly_scheduler")
                if res.get("status") == "PROMOTED":
                    predictor.reload_model()
                    print(f"[Floracle ML Scheduler] Promoted model {res.get('model_metadata', {}).get('model_version')}")
        except Exception as e:
            print(f"[Floracle ML Scheduler] Scheduled check failed: {e}")


def run_server(port=PORT):
    auto_retrain_enabled = os.environ.get("FLORACLE_AUTO_RETRAIN", "true").lower() in ("1", "true", "yes")
    stop_event = threading.Event()
    if auto_retrain_enabled:
        t = threading.Thread(target=_monthly_catchup_loop, args=(stop_event,), daemon=True)
        t.start()

    server = ThreadingHTTPServer(("0.0.0.0", port), PredictionRequestHandler)
    print(f"[Floracle ML & Advisor] Microservice running on http://localhost:{port} (auto_monthly_retrain={auto_retrain_enabled})")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n[Floracle ML & Advisor] Server stopped.")
        stop_event.set()
        server.server_close()


if __name__ == "__main__":
    p = int(sys.argv[1]) if len(sys.argv) > 1 and sys.argv[1].isdigit() else PORT
    run_server(p)
