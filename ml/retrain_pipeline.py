"""
Floracle Automated Monthly ML Retraining Pipeline
Orchestrates the end-to-end monthly refresh cycle:
  1. Exports newly accrued real hardware telemetry from PostgreSQL (Supabase)
  2. Segments, physics-filters, and merges it with our Kaggle baseline dataset
  3. Benchmarks candidate models (Ridge, RandomForest, ExtraTrees)
  4. Enforces safety/accuracy promotion gates
  5. Archives the old model, atomically swaps the new `.joblib`, and records an audit log

Can be invoked via:
  - Spring Boot monthly @Scheduled cron (`POST /api/ml/retrain` / `MlRetrainingJob`)
  - Python microservice endpoint (`POST /retrain`)
  - GitHub Actions monthly cron (`.github/workflows/monthly-ml-retrain.yml`)
  - Standalone CLI (`python3 retrain_pipeline.py`)
"""

import os
import json
import threading
from datetime import datetime, timedelta
from typing import Dict, Any, Optional

from supabase_exporter import export_supabase_telemetry, DEFAULT_EXPORT_PATH
from train_model import train_and_export_model


SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
MODEL_PATH = os.path.join(SCRIPT_DIR, "floracle_soil_model.joblib")
METADATA_PATH = os.path.join(SCRIPT_DIR, "model_metadata.json")
HISTORY_PATH = os.path.join(SCRIPT_DIR, "retraining_history.json")

_RETRAIN_LOCK = threading.Lock()


def load_metadata(metadata_path: str = METADATA_PATH) -> Dict[str, Any]:
    if not os.path.exists(metadata_path):
        return {}
    try:
        with open(metadata_path, "r") as f:
            return json.load(f)
    except Exception:
        return {}


def load_retraining_history(history_path: str = HISTORY_PATH) -> list:
    if not os.path.exists(history_path):
        return []
    try:
        with open(history_path, "r") as f:
            data = json.load(f)
            return data if isinstance(data, list) else []
    except Exception:
        return []


def should_retrain_for_new_month(
    metadata_path: str = METADATA_PATH,
    max_age_days: int = 30,
    now: Optional[datetime] = None,
) -> bool:
    """
    Returns True if no model metadata exists, the model is >= `max_age_days` old,
    or we have entered a new calendar month since the last training run.
    """
    now = now or datetime.now()
    meta = load_metadata(metadata_path)
    trained_raw = meta.get("trained_at")
    if not trained_raw:
        return True
    try:
        trained_dt = datetime.fromisoformat(trained_raw)
    except Exception:
        return True

    if (now - trained_dt) >= timedelta(days=max_age_days):
        return True
    if (trained_dt.year, trained_dt.month) < (now.year, now.month):
        return True
    return False


def _append_history(entry: Dict[str, Any], history_path: str = HISTORY_PATH, max_entries: int = 36) -> None:
    history = load_retraining_history(history_path)
    history.append(entry)
    history = history[-max_entries:]
    with open(history_path, "w") as f:
        json.dump(history, f, indent=2)


def run_monthly_retraining(
    lookback_days: Optional[int] = None,
    force: bool = True,
    export_from_db: bool = True,
    allow_offline_fallback: bool = True,
    trigger_source: str = "manual",
) -> Dict[str, Any]:
    """
    Executes the full automated export + retrain + validate + promote pipeline under a reentrancy lock.
    """
    if not _RETRAIN_LOCK.acquire(blocking=False):
        return {
            "status": "SKIPPED_ALREADY_RUNNING",
            "message": "Another retraining job is currently in progress.",
        }

    try:
        if not force and not should_retrain_for_new_month():
            meta = load_metadata()
            return {
                "status": "SKIPPED_NOT_DUE",
                "message": "Current model is up to date for this month.",
                "current_model_version": meta.get("model_version"),
                "trained_at": meta.get("trained_at"),
            }

        previous_meta = load_metadata()
        export_summary: Dict[str, Any] = {"status": "SKIPPED_DB_DISABLED"}

        if export_from_db:
            try:
                export_summary = export_supabase_telemetry(
                    output_path=DEFAULT_EXPORT_PATH,
                    lookback_days=lookback_days,
                )
            except Exception as db_err:
                if not allow_offline_fallback:
                    raise
                export_summary = {
                    "status": "OFFLINE_FALLBACK",
                    "error": str(db_err),
                    "cached_csv_exists": os.path.exists(DEFAULT_EXPORT_PATH),
                }

        new_meta = train_and_export_model(
            data_path="data/kaggle_iot_soil_moisture.csv",
            output_model_path=MODEL_PATH,
            output_metadata_path=METADATA_PATH,
            real_data_path=DEFAULT_EXPORT_PATH,
            enforce_gate=True,
            archive_previous=True,
        )

        record = {
            "timestamp": datetime.now().isoformat(),
            "trigger": trigger_source,
            "status": "PROMOTED",
            "previous_version": previous_meta.get("model_version"),
            "new_version": new_meta.get("model_version"),
            "model_name": new_meta.get("model_name"),
            "total_samples": new_meta.get("sample_count"),
            "kaggle_samples": new_meta.get("kaggle_samples"),
            "real_hardware_samples": new_meta.get("real_hardware_samples"),
            "metrics": new_meta.get("metrics"),
            "export_status": export_summary.get("status"),
        }
        _append_history(record)

        return {
            "status": "PROMOTED",
            "trigger": trigger_source,
            "export": export_summary,
            "previous_version": previous_meta.get("model_version"),
            "model_metadata": new_meta,
        }

    except Exception as exc:
        failure_record = {
            "timestamp": datetime.now().isoformat(),
            "trigger": trigger_source,
            "status": "FAILED_KEPT_PREVIOUS",
            "error": str(exc),
        }
        _append_history(failure_record)
        return {
            "status": "FAILED_KEPT_PREVIOUS",
            "trigger": trigger_source,
            "error": str(exc),
        }
    finally:
        _RETRAIN_LOCK.release()


if __name__ == "__main__":
    import argparse
    parser = argparse.ArgumentParser(description="Floracle Automated Monthly ML Retraining Pipeline")
    parser.add_argument("--lookback-days", type=int, default=None, help="Recent days to pull incrementally from Supabase")
    parser.add_argument("--respect-schedule", action="store_true", help="Only run if a new month or 30+ days have passed")
    parser.add_argument("--no-db", action="store_true", help="Skip live Supabase query and train from cached CSV files")
    args = parser.parse_args()

    res = run_monthly_retraining(
        lookback_days=args.lookback_days,
        force=not args.respect_schedule,
        export_from_db=not args.no_db,
        trigger_source="cli",
    )
    print(json.dumps(res, indent=2))
