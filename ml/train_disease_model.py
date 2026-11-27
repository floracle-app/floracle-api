"""
Floracle Plant Disease & Health Model Training Pipeline
Trains 3 complementary Kaggle-backed models tailored to Floracle's IoT + Camera architecture:
  1. Telemetry Stress Classifier (`floracle_stress_model.joblib`):
     Trained on `ziya07/plant-health-data` mapped strictly to Floracle's 5 real sensor channels
     (Soil Moisture, Ambient Temp, Soil Temp, Humidity, Lux + engineered VPD & temp differential).
     Classes: Healthy, Moderate Stress, High Stress.
  2. Environmental Pathogen/Disease Risk Classifier (`floracle_disease_risk_model.joblib`):
     Trained on `turakut/plant-disease-classification` (10,000 samples) modeling how warm/humid
     microclimates & excessive soil wetness elevate fungal/bacterial disease outbreak probability.
  3. Houseplant Leaf Vision Classifier (`floracle_leaf_health_model.joblib`):
     Transfer-learned MobileNetV3-Small embedding head trained on 1,005 real indoor houseplant photos
     from `gauravsaklani00/indoor-plant-leaf-health-dataset` & `tarieretimitimi/houseplant-health-classification-dataset`.
"""

import os
import json
import math
import joblib
import numpy as np
import pandas as pd
from datetime import datetime
from typing import Dict, Any, Optional

from sklearn.model_selection import train_test_split, StratifiedKFold, cross_val_score
from sklearn.preprocessing import StandardScaler
from sklearn.pipeline import Pipeline
from sklearn.ensemble import RandomForestClassifier, ExtraTreesClassifier, GradientBoostingClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import accuracy_score, f1_score, roc_auc_score

from download_disease_datasets import download_tabular_datasets, download_image_datasets, DATA_DIR, IMAGES_DIR
from train_model import _atomic_dump_joblib, _atomic_write_json

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
STRESS_MODEL_PATH = os.path.join(SCRIPT_DIR, "floracle_stress_model.joblib")
DISEASE_RISK_MODEL_PATH = os.path.join(SCRIPT_DIR, "floracle_disease_risk_model.joblib")
LEAF_MODEL_PATH = os.path.join(SCRIPT_DIR, "floracle_leaf_health_model.joblib")
DISEASE_METADATA_PATH = os.path.join(SCRIPT_DIR, "disease_model_metadata.json")


def _compute_vpd_series(temp_c: pd.Series, hum_pct: pd.Series) -> pd.Series:
    svp = 0.61078 * np.exp((17.27 * temp_c) / (temp_c + 237.3))
    avp = svp * (hum_pct / 100.0)
    return np.maximum(0.1, svp - avp)


def train_stress_classifier() -> Dict[str, Any]:
    csv_path = os.path.join(DATA_DIR, "kaggle_plant_health_telemetry.csv")
    df = pd.read_csv(csv_path)

    feat_df = pd.DataFrame({
        "soil_moisture_pct": pd.to_numeric(df["Soil_Moisture"], errors="coerce"),
        "ambient_temp_c": pd.to_numeric(df["Ambient_Temperature"], errors="coerce"),
        "soil_temp_c": pd.to_numeric(df["Soil_Temperature"], errors="coerce"),
        "ambient_humidity": pd.to_numeric(df["Humidity"], errors="coerce"),
        "lux": pd.to_numeric(df["Light_Intensity"], errors="coerce").clip(lower=1.0),
    })
    feat_df["vpd"] = _compute_vpd_series(feat_df["ambient_temp_c"], feat_df["ambient_humidity"])
    feat_df["log_lux"] = np.log10(np.maximum(1.0, feat_df["lux"]))
    feat_df["temp_diff_c"] = feat_df["ambient_temp_c"] - feat_df["soil_temp_c"]
    feat_df.drop(columns=["lux"], inplace=True)

    y = df["Plant_Health_Status"].astype(str)
    X_train, X_test, y_train, y_test = train_test_split(feat_df, y, test_size=0.2, random_state=42, stratify=y)

    candidates = {
        "RandomForestClassifier": Pipeline([
            ("scaler", StandardScaler()),
            ("clf", RandomForestClassifier(n_estimators=120, max_depth=10, min_samples_leaf=2, random_state=42, n_jobs=-1)),
        ]),
        "ExtraTreesClassifier": Pipeline([
            ("scaler", StandardScaler()),
            ("clf", ExtraTreesClassifier(n_estimators=120, max_depth=10, min_samples_leaf=2, random_state=42, n_jobs=-1)),
        ]),
        "GradientBoostingClassifier": Pipeline([
            ("scaler", StandardScaler()),
            ("clf", GradientBoostingClassifier(n_estimators=100, max_depth=4, random_state=42)),
        ]),
    }

    best_name, best_pipe, best_cv = None, None, -1.0
    cv = StratifiedKFold(n_splits=5, shuffle=True, random_state=42)
    benchmarks = {}

    for name, pipe in candidates.items():
        cv_acc = cross_val_score(pipe, X_train, y_train, cv=cv, scoring="accuracy")
        pipe.fit(X_train, y_train)
        preds = pipe.predict(X_test)
        test_acc = float(accuracy_score(y_test, preds))
        test_f1 = float(f1_score(y_test, preds, average="weighted"))
        benchmarks[name] = {
            "cv_accuracy": round(float(cv_acc.mean()), 4),
            "test_accuracy": round(test_acc, 4),
            "weighted_f1": round(test_f1, 4),
        }
        if float(cv_acc.mean()) > best_cv:
            best_cv = float(cv_acc.mean())
            best_name = name
            best_pipe = pipe

    # Fit winner on all cleaned splits after holdout verification? Keep holdout-verified pipe cleanly or refit cleanly
    _atomic_dump_joblib(best_pipe, STRESS_MODEL_PATH)
    return {
        "dataset": "ziya07/plant-health-data (kaggle_plant_health_telemetry.csv)",
        "sample_count": int(len(feat_df)),
        "features": list(feat_df.columns),
        "classes": sorted(y.unique().tolist()),
        "model_name": best_name,
        "metrics": benchmarks[best_name],
        "benchmarks": benchmarks,
        "artifact": os.path.basename(STRESS_MODEL_PATH),
    }


def train_disease_risk_classifier() -> Dict[str, Any]:
    csv_path = os.path.join(DATA_DIR, "kaggle_plant_disease_risk.csv")
    df = pd.read_csv(csv_path)

    temp = pd.to_numeric(df["temperature"], errors="coerce").clip(5.0, 45.0)
    hum = pd.to_numeric(df["humidity"], errors="coerce").clip(5.0, 99.0)
    rain = pd.to_numeric(df["rainfall"], errors="coerce").clip(lower=0.0)
    # Map empirical rainfall percentile monotonically into indoor soil moisture range [15%, 95%]
    wetness_pct = rain.rank(pct=True) * 80.0 + 15.0

    feat_df = pd.DataFrame({
        "ambient_temp_c": temp,
        "ambient_humidity": hum,
        "soil_moisture_pct": wetness_pct,
        "vpd": _compute_vpd_series(temp, hum),
    })
    y = df["disease_present"].astype(int)

    X_train, X_test, y_train, y_test = train_test_split(feat_df, y, test_size=0.2, random_state=42, stratify=y)
    candidates = {
        "GradientBoostingClassifier": Pipeline([
            ("scaler", StandardScaler()),
            ("clf", GradientBoostingClassifier(n_estimators=120, max_depth=4, random_state=42)),
        ]),
        "RandomForestClassifier": Pipeline([
            ("scaler", StandardScaler()),
            ("clf", RandomForestClassifier(n_estimators=100, max_depth=9, min_samples_leaf=4, class_weight="balanced", random_state=42, n_jobs=-1)),
        ]),
    }

    best_name, best_pipe, best_auc = None, None, -1.0
    cv = StratifiedKFold(n_splits=5, shuffle=True, random_state=42)
    benchmarks = {}

    for name, pipe in candidates.items():
        cv_auc = cross_val_score(pipe, X_train, y_train, cv=cv, scoring="roc_auc")
        pipe.fit(X_train, y_train)
        preds = pipe.predict(X_test)
        probs = pipe.predict_proba(X_test)[:, 1]
        benchmarks[name] = {
            "cv_roc_auc": round(float(cv_auc.mean()), 4),
            "test_roc_auc": round(float(roc_auc_score(y_test, probs)), 4),
            "test_accuracy": round(float(accuracy_score(y_test, preds)), 4),
            "weighted_f1": round(float(f1_score(y_test, preds, average="weighted")), 4),
        }
        if float(cv_auc.mean()) > best_auc:
            best_auc = float(cv_auc.mean())
            best_name = name
            best_pipe = pipe

    _atomic_dump_joblib(best_pipe, DISEASE_RISK_MODEL_PATH)
    return {
        "dataset": "turakut/plant-disease-classification (kaggle_plant_disease_risk.csv)",
        "sample_count": int(len(feat_df)),
        "features": list(feat_df.columns),
        "classes": {"0": "Low Pathogen Risk", "1": "Elevated Disease Risk"},
        "model_name": best_name,
        "metrics": benchmarks[best_name],
        "benchmarks": benchmarks,
        "artifact": os.path.basename(DISEASE_RISK_MODEL_PATH),
    }


def train_leaf_vision_classifier() -> Optional[Dict[str, Any]]:
    try:
        import torch
        from PIL import Image
        from torchvision.models import mobilenet_v3_small, MobileNet_V3_Small_Weights
    except ImportError:
        return None

    image_paths, labels = [], []
    valid_exts = (".jpg", ".jpeg", ".png", ".webp")
    for root_dir, _, files in os.walk(IMAGES_DIR):
        low_dir = root_dir.lower()
        if "unhealthy" in low_dir or "diseased" in low_dir:
            lbl = 1
        elif "healthy" in low_dir:
            lbl = 0
        else:
            continue
        for fn in files:
            if fn.lower().endswith(valid_exts):
                image_paths.append(os.path.join(root_dir, fn))
                labels.append(lbl)

    if len(image_paths) < 50:
        return None

    weights = MobileNet_V3_Small_Weights.DEFAULT
    preprocess = weights.transforms()
    backbone = mobilenet_v3_small(weights=weights)
    backbone.classifier[3] = torch.nn.Identity()
    backbone.eval()
    device = torch.device("mps" if torch.backends.mps.is_available() else "cpu")
    backbone = backbone.to(device)

    tensors, kept_labels = [], []
    for p, lbl in zip(image_paths, labels):
        try:
            with Image.open(p) as im:
                tensors.append(preprocess(im.convert("RGB")))
                kept_labels.append(lbl)
        except Exception:
            continue

    embs = []
    with torch.no_grad():
        for i in range(0, len(tensors), 32):
            xb = torch.stack(tensors[i:i + 32]).to(device)
            embs.append(backbone(xb).cpu().numpy())

    X = np.vstack(embs)
    y = np.array(kept_labels)

    X_train, X_test, y_train, y_test = train_test_split(X, y, test_size=0.2, random_state=42, stratify=y)
    pipe = Pipeline([
        ("scaler", StandardScaler()),
        ("clf", LogisticRegression(C=0.5, max_iter=1000, class_weight="balanced")),
    ])
    cv = StratifiedKFold(n_splits=5, shuffle=True, random_state=42)
    cv_acc = cross_val_score(pipe, X_train, y_train, cv=cv, scoring="accuracy")
    cv_auc = cross_val_score(pipe, X_train, y_train, cv=cv, scoring="roc_auc")

    pipe.fit(X_train, y_train)
    preds = pipe.predict(X_test)
    probs = pipe.predict_proba(X_test)[:, 1]
    metrics = {
        "cv_accuracy": round(float(cv_acc.mean()), 4),
        "cv_roc_auc": round(float(cv_auc.mean()), 4),
        "test_accuracy": round(float(accuracy_score(y_test, preds)), 4),
        "test_roc_auc": round(float(roc_auc_score(y_test, probs)), 4),
    }

    # Refit on full 1,005 curated indoor houseplant embeddings after verifying holdout CV metrics
    pipe.fit(X, y)
    _atomic_dump_joblib(pipe, LEAF_MODEL_PATH)

    return {
        "dataset": "gauravsaklani00/indoor-plant-leaf-health-dataset + tarieretimitimi/houseplant-health-classification-dataset",
        "backbone": "MobileNetV3-Small (1024-d visual embeddings)",
        "classifier_head": "StandardScaler + LogisticRegression(C=0.5, class_weight='balanced')",
        "sample_count": int(len(y)),
        "healthy_count": int(np.sum(y == 0)),
        "unhealthy_count": int(np.sum(y == 1)),
        "classes": {"0": "Healthy Leaf", "1": "Unhealthy / Diseased Leaf"},
        "metrics": metrics,
        "artifact": os.path.basename(LEAF_MODEL_PATH),
    }


def train_all_disease_models(include_vision: bool = True) -> Dict[str, Any]:
    download_tabular_datasets(force=False)
    if include_vision:
        try:
            download_image_datasets(force=False)
        except Exception as e:
            print(f"[DiseaseTrain] Image dataset download skipped ({e}), checking cache...")

    print("[1/3] Training Telemetry Plant Stress Classifier...")
    stress_meta = train_stress_classifier()
    print(f"      Winner: {stress_meta['model_name']} | CV Acc: {stress_meta['metrics']['cv_accuracy']}")

    print("[2/3] Training Environmental Pathogen/Disease Risk Classifier...")
    risk_meta = train_disease_risk_classifier()
    print(f"      Winner: {risk_meta['model_name']} | Test AUC: {risk_meta['metrics']['test_roc_auc']} | Acc: {risk_meta['metrics']['test_accuracy']}")

    vision_meta = None
    if include_vision and os.path.exists(IMAGES_DIR):
        print("[3/3] Training Indoor Houseplant Leaf Vision Classifier (MobileNetV3-Small + LogisticRegression)...")
        vision_meta = train_leaf_vision_classifier()
        if vision_meta:
            print(f"      Vision CV Acc: {vision_meta['metrics']['cv_accuracy']} | CV AUC: {vision_meta['metrics']['cv_roc_auc']}")
    else:
        print("[3/3] Skipped vision training (use --with-images to retrain vision head).")

    summary = {
        "trained_at": datetime.now().isoformat(),
        "stress_classifier": stress_meta,
        "disease_risk_classifier": risk_meta,
        "leaf_vision_classifier": vision_meta,
    }
    _atomic_write_json(summary, DISEASE_METADATA_PATH)
    return summary


if __name__ == "__main__":
    import argparse
    parser = argparse.ArgumentParser(description="Train Floracle Plant Disease & Stress Models")
    parser.add_argument("--no-vision", action="store_true", help="Train tabular sensor/disease models only")
    args = parser.parse_args()
    res = train_all_disease_models(include_vision=not args.no_vision)
    print(json.dumps(res, indent=2))
