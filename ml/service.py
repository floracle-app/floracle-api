"""
Floracle ML & AI Advisor Microservice
Lightweight REST API service serving:
  - Scikit-Learn Predictive Watering Engine
  - Real-world IoT Sensor Sample Calibration (for Katie's hardware)
  - Plant Health Diagnostic Advisor (Gemini LLM & Botanical Matrix)
Runs on port 8082.
"""

from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler
import json
import os
import sys
from datetime import datetime, timedelta
from predictor import WateringPredictor, _first_not_none
from synthetic_data import generate_drying_cycle
from advisor import PlantHealthAdvisor

try:
    from data_cleaner import SensorDataCleaner
    cleaner = SensorDataCleaner()
except ImportError:
    cleaner = None

PORT = 8082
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

    def do_GET(self):
        if self.path == "/health":
            self._set_headers(200)
            self.wfile.write(json.dumps({
                "status": "UP",
                "service": "floracle-ml",
                "sklearn_model_loaded": predictor.sklearn_model is not None,
                "timestamp": datetime.now().isoformat(),
            }).encode("utf-8"))

        elif self.path in ["/model/metadata", "/metadata"]:
            meta_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "model_metadata.json")
            if os.path.exists(meta_path):
                with open(meta_path, "r") as f:
                    data = json.load(f)
                self._set_headers(200)
                self.wfile.write(json.dumps(data, indent=2).encode("utf-8"))
            else:
                self._set_headers(404)
                self.wfile.write(json.dumps({"error": "Metadata not found"}).encode("utf-8"))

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
            self._set_headers(200)
            self.wfile.write(json.dumps(result, indent=2).encode("utf-8"))
        else:
            self._set_headers(404)
            self.wfile.write(json.dumps({"error": "Endpoint not found"}).encode("utf-8"))

    def do_POST(self):
        if self.path == "/predict":
            try:
                payload = self._read_json_body()

                vessel_id = payload.get("vessel_id", "unknown-vessel")
                vessel_readings = payload.get("vessel_readings", [])
                plant_info = payload.get("plant_info", {})
                vessel_info = payload.get("vessel_info", {})
                zone_readings = payload.get("zone_readings", [])

                result = predictor.predict(
                    vessel_id=vessel_id,
                    vessel_readings=vessel_readings,
                    plant_info=plant_info,
                    vessel_info=vessel_info,
                    zone_readings=zone_readings,
                )

                self._set_headers(200)
                self.wfile.write(json.dumps(result).encode("utf-8"))
            except Exception as e:
                self._set_headers(400)
                self.wfile.write(json.dumps({"error": str(e)}).encode("utf-8"))

        elif self.path in ["/calibrate/sensor-sample", "/calibrate"]:
            """
            Accepts real sensor telemetry sample (e.g. from Katie's hardware) to calibrate
            and test sensor data cleaning and prediction.
            """
            try:
                payload = self._read_json_body()

                samples = payload.get("samples", [])
                pot_size = payload.get("pot_size_inches", 8)
                plant_name = payload.get("plant_name", "Houseplant")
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

                response = {
                    "calibration_status": "CALIBRATED_CLEAN",
                    "sample_count": len(cleaned_samples),
                    "latest_cleaned_moisture_pct": cleaned_samples[-1]["soil_moisture"] if cleaned_samples else None,
                    "prediction": prediction
                }

                self._set_headers(200)
                self.wfile.write(json.dumps(response, indent=2).encode("utf-8"))
            except Exception as e:
                self._set_headers(400)
                self.wfile.write(json.dumps({"error": str(e)}).encode("utf-8"))

        elif self.path in ["/diagnose", "/advisor"]:
            try:
                payload = self._read_json_body()

                plant_name = payload.get("plant_name", "Houseplant")
                observation = payload.get("observation", "")
                sensor_summary = payload.get("sensor_summary", {})
                plant_limits = payload.get("plant_limits", {})

                diagnosis = advisor.diagnose(
                    plant_name=plant_name,
                    user_observation=observation,
                    sensor_summary=sensor_summary,
                    plant_limits=plant_limits
                )

                self._set_headers(200)
                self.wfile.write(json.dumps(diagnosis, indent=2).encode("utf-8"))
            except Exception as e:
                self._set_headers(400)
                self.wfile.write(json.dumps({"error": str(e)}).encode("utf-8"))
        else:
            self._set_headers(404)
            self.wfile.write(json.dumps({"error": "Endpoint not found"}).encode("utf-8"))


def run_server(port=PORT):
    server = ThreadingHTTPServer(("0.0.0.0", port), PredictionRequestHandler)
    print(f"[Floracle ML & Advisor] Microservice running on http://localhost:{port}")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n[Floracle ML & Advisor] Server stopped.")
        server.server_close()


if __name__ == "__main__":
    p = int(sys.argv[1]) if len(sys.argv) > 1 and sys.argv[1].isdigit() else PORT
    run_server(p)
