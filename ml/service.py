"""
Floracle ML & AI Advisor Microservice
Lightweight REST API service built on Python standard library (no extra pip dependencies required).
Runs on port 8082 to serve prediction and plant health diagnostic requests.
"""

from http.server import HTTPServer, BaseHTTPRequestHandler
import json
import sys
from datetime import datetime, timedelta
from predictor import WateringPredictor
from synthetic_data import generate_drying_cycle
from advisor import PlantHealthAdvisor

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

    def do_GET(self):
        if self.path == "/health":
            self._set_headers(200)
            self.wfile.write(json.dumps({
                "status": "UP",
                "service": "floracle-ml",
                "timestamp": datetime.now().isoformat(),
            }).encode("utf-8"))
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
                content_length = int(self.headers.get("Content-Length", 0))
                body = self.rfile.read(content_length).decode("utf-8")
                payload = json.loads(body)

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

        elif self.path in ["/diagnose", "/advisor"]:
            try:
                content_length = int(self.headers.get("Content-Length", 0))
                body = self.rfile.read(content_length).decode("utf-8")
                payload = json.loads(body)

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
    server = HTTPServer(("0.0.0.0", port), PredictionRequestHandler)
    print(f"[Floracle ML & Advisor] Microservice running on http://localhost:{port}")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n[Floracle ML & Advisor] Server stopped.")
        server.server_close()


if __name__ == "__main__":
    p = int(sys.argv[1]) if len(sys.argv) > 1 and sys.argv[1].isdigit() else PORT
    run_server(p)
