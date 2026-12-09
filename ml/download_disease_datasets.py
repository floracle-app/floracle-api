"""
Floracle Kaggle Plant Disease & Health Dataset Downloader
Fetches curated, CC0 / CC-BY open-access plant health, disease risk, and indoor leaf
health datasets via Kaggle's official public dataset API.
"""

import io
import os
import zipfile
import urllib.request
from typing import Dict, Any

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
DATA_DIR = os.path.join(SCRIPT_DIR, "data")
IMAGES_DIR = os.path.join(DATA_DIR, "raw_leaf_images")

TABULAR_DATASETS = {
    "ziya07/plant-health-data": {
        "target_file": "kaggle_plant_health_telemetry.csv",
        "license": "CC0: Public Domain",
        "purpose": "Sensor-channel plant stress classification (Healthy / Moderate Stress / High Stress)",
    },
    "turakut/plant-disease-classification": {
        "target_file": "kaggle_plant_disease_risk.csv",
        "license": "CC0: Public Domain",
        "purpose": "Environmental temperature/humidity/wetness pathogen outbreak probability",
    },
}

IMAGE_DATASETS = {
    "gauravsaklani00/indoor-plant-leaf-health-dataset": {
        "subdir": "indoor_leaf_health",
        "license": "CC BY-SA 4.0",
        "purpose": "914 indoor plant leaf images labeled Healthy vs Unhealthy",
    },
    "tarieretimitimi/houseplant-health-classification-dataset": {
        "subdir": "houseplant_health",
        "license": "CC BY-SA 4.0",
        "purpose": "91 home/nursery houseplant photos labeled Healthy vs Unhealthy",
    },
}


def _download_kaggle_zip(dataset_ref: str, timeout: int = 30) -> bytes:
    url = f"https://www.kaggle.com/api/v1/datasets/download/{dataset_ref}"
    req = urllib.request.Request(url, headers={"User-Agent": "Floracle/1.0"})
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return resp.read()


def download_tabular_datasets(force: bool = False) -> Dict[str, Any]:
    os.makedirs(DATA_DIR, exist_ok=True)
    results = {}

    for ref, meta in TABULAR_DATASETS.items():
        dest = os.path.join(DATA_DIR, meta["target_file"])
        if os.path.exists(dest) and not force:
            results[ref] = {"status": "CACHED", "path": dest}
            continue

        raw_zip = _download_kaggle_zip(ref)
        with zipfile.ZipFile(io.BytesIO(raw_zip)) as zf:
            csv_names = [n for n in zf.namelist() if n.endswith(".csv")]
            if not csv_names:
                raise RuntimeError(f"No CSV file found in {ref}")
            with open(dest, "wb") as f:
                f.write(zf.read(csv_names[0]))
        results[ref] = {"status": "DOWNLOADED", "path": dest}

    return results


def download_image_datasets(force: bool = False) -> Dict[str, Any]:
    os.makedirs(IMAGES_DIR, exist_ok=True)
    results = {}

    for ref, meta in IMAGE_DATASETS.items():
        dest_dir = os.path.join(IMAGES_DIR, meta["subdir"])
        if os.path.exists(dest_dir) and os.listdir(dest_dir) and not force:
            results[ref] = {"status": "CACHED", "path": dest_dir}
            continue

        os.makedirs(dest_dir, exist_ok=True)
        raw_zip = _download_kaggle_zip(ref, timeout=60)
        with zipfile.ZipFile(io.BytesIO(raw_zip)) as zf:
            zf.extractall(dest_dir)
        results[ref] = {"status": "DOWNLOADED", "path": dest_dir}

    return results


if __name__ == "__main__":
    import argparse
    import json

    parser = argparse.ArgumentParser(description="Download curated Kaggle plant disease datasets")
    parser.add_argument("--with-images", action="store_true", help="Also fetch indoor houseplant leaf image sets")
    parser.add_argument("--force", action="store_true", help="Re-download cached datasets")
    args = parser.parse_args()

    out = {"tabular": download_tabular_datasets(force=args.force)}
    if args.with_images:
        out["images"] = download_image_datasets(force=args.force)
    print(json.dumps(out, indent=2))
