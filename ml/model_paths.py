"""
Locations of the watering model artifacts that retraining rewrites.

FLORACLE_MODEL_DIR moves them to a persistent directory (e.g. a Docker bind mount);
unset, they live next to the code. Disease/leaf models are only trained offline and
stay with the code.
"""

import os

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
MODEL_DIR = os.environ.get("FLORACLE_MODEL_DIR") or SCRIPT_DIR

SOIL_MODEL_FILE = "floracle_soil_model.joblib"
METADATA_FILE = "model_metadata.json"
HISTORY_FILE = "retraining_history.json"

MODEL_PATH = os.path.join(MODEL_DIR, SOIL_MODEL_FILE)
METADATA_PATH = os.path.join(MODEL_DIR, METADATA_FILE)
HISTORY_PATH = os.path.join(MODEL_DIR, HISTORY_FILE)
