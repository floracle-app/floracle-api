"""
Seeds FLORACLE_MODEL_DIR with the watering model shipped in the image.

Copies the bundled model and metadata when the directory has none, or when the
bundled model_version is newer (e.g. a retrain committed to the repo). A newer
model produced by in-container retraining is kept. History is only seeded once.
"""

import json
import os
import shutil

from model_paths import SCRIPT_DIR, MODEL_DIR, SOIL_MODEL_FILE, METADATA_FILE, HISTORY_FILE


def _model_version(directory: str) -> str:
    try:
        with open(os.path.join(directory, METADATA_FILE), "r") as f:
            return json.load(f).get("model_version") or ""
    except (OSError, ValueError):
        return ""


def _copy(name: str) -> None:
    src = os.path.join(SCRIPT_DIR, name)
    if os.path.exists(src):
        shutil.copy2(src, os.path.join(MODEL_DIR, name))


def main() -> None:
    if os.path.abspath(MODEL_DIR) == os.path.abspath(SCRIPT_DIR):
        print("[seed] FLORACLE_MODEL_DIR not set; using bundled model in place.")
        return

    os.makedirs(MODEL_DIR, exist_ok=True)
    bundled = _model_version(SCRIPT_DIR)
    current = _model_version(MODEL_DIR)
    has_model = os.path.exists(os.path.join(MODEL_DIR, SOIL_MODEL_FILE))

    # Versions are "vYYYY.MM.DD.HHMMSS", so string order is chronological.
    if not has_model or bundled > current:
        _copy(SOIL_MODEL_FILE)
        _copy(METADATA_FILE)
        print(f"[seed] Installed bundled model {bundled or '(unversioned)'} (was {current or 'none'}).")
    else:
        print(f"[seed] Keeping model {current} (bundled {bundled or 'none'}).")

    if not os.path.exists(os.path.join(MODEL_DIR, HISTORY_FILE)):
        _copy(HISTORY_FILE)


if __name__ == "__main__":
    main()
