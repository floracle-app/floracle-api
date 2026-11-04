"""
Floracle Scikit-Learn Model Training & Evaluation Pipeline
Trains regression models on cleaned Kaggle IoT soil moisture data to predict hours until next watering.
Exports the trained model pipeline via joblib for production inference.
"""

import os
import json
import joblib
import pandas as pd
import numpy as np
from datetime import datetime

from sklearn.model_selection import train_test_split, cross_val_score
from sklearn.preprocessing import StandardScaler
from sklearn.pipeline import Pipeline
from sklearn.linear_model import Ridge
from sklearn.ensemble import RandomForestRegressor
from sklearn.metrics import r2_score, mean_squared_error, mean_absolute_error

from data_cleaner import SensorDataCleaner


def train_and_export_model(
    data_path: str = "data/kaggle_iot_soil_moisture.csv",
    output_model_path: str = "floracle_soil_model.joblib",
    output_metadata_path: str = "model_metadata.json"
):
    print("=" * 60)
    print(" Floracle ML: Scikit-Learn Training & Calibration Pipeline")
    print("=" * 60)

    # Resolve paths relative to script directory
    script_dir = os.path.dirname(os.path.abspath(__file__))
    full_data_path = os.path.join(script_dir, data_path)
    full_model_path = os.path.join(script_dir, output_model_path)
    full_metadata_path = os.path.join(script_dir, output_metadata_path)

    print(f"[1/5] Loading raw Kaggle dataset from: {full_data_path}")
    if not os.path.exists(full_data_path):
        raise FileNotFoundError(f"Dataset not found at {full_data_path}")

    raw_df = pd.read_csv(full_data_path)
    print(f"      Loaded {len(raw_df)} raw records with columns: {list(raw_df.columns)}")

    # 2. Data Cleaning
    print("[2/5] Executing SensorDataCleaner pipeline...")
    cleaner = SensorDataCleaner()
    clean_df = cleaner.clean_dataframe(raw_df)
    X, y = cleaner.extract_features_and_target(clean_df, target_col="hours_to_drought")
    print(f"      Cleaned dataset has {len(X)} samples.")
    print(f"      Selected Features: {list(X.columns)}")

    # 3. Train/Test Split
    print("[3/5] Performing 80/20 train/test split...")
    X_train, X_test, y_train, y_test = train_test_split(
        X, y, test_size=0.2, random_state=42
    )
    print(f"      Training samples: {len(X_train)}, Testing samples: {len(X_test)}")

    # 4. Model Benchmarking (Ridge vs. Random Forest)
    print("[4/5] Training and comparing Scikit-Learn models...")
    
    # Candidate 1: L2 Regularized Ridge Linear Regression
    ridge_pipeline = Pipeline([
        ("scaler", StandardScaler()),
        ("regressor", Ridge(alpha=1.5))
    ])
    ridge_pipeline.fit(X_train, y_train)
    ridge_preds = ridge_pipeline.predict(X_test)
    ridge_r2 = r2_score(y_test, ridge_preds)
    ridge_mae = mean_absolute_error(y_test, ridge_preds)
    ridge_rmse = np.sqrt(mean_squared_error(y_test, ridge_preds))
    print(f"      [Model A] Ridge Regression (alpha=1.5):")
    print(f"                R²: {ridge_r2:.4f} | MAE: {ridge_mae:.2f} hrs | RMSE: {ridge_rmse:.2f} hrs")

    # Candidate 2: Random Forest Ensemble Regressor
    rf_pipeline = Pipeline([
        ("scaler", StandardScaler()),
        ("regressor", RandomForestRegressor(
            n_estimators=100,
            max_depth=8,
            min_samples_split=4,
            random_state=42
        ))
    ])
    rf_pipeline.fit(X_train, y_train)
    rf_preds = rf_pipeline.predict(X_test)
    rf_r2 = r2_score(y_test, rf_preds)
    rf_mae = mean_absolute_error(y_test, rf_preds)
    rf_rmse = np.sqrt(mean_squared_error(y_test, rf_preds))
    print(f"      [Model B] Random Forest Regressor (100 trees, max_depth=8):")
    print(f"                R²: {rf_r2:.4f} | MAE: {rf_mae:.2f} hrs | RMSE: {rf_rmse:.2f} hrs")

    # Select best model based on R²
    if rf_r2 >= ridge_r2:
        best_name = "RandomForestRegressor"
        best_pipeline = rf_pipeline
        best_r2, best_mae, best_rmse = rf_r2, rf_mae, rf_rmse
    else:
        best_name = "Ridge"
        best_pipeline = ridge_pipeline
        best_r2, best_mae, best_rmse = ridge_r2, ridge_mae, ridge_rmse

    # 5. Model Serialization
    print(f"[5/5] Exporting best model ({best_name}) to: {full_model_path}")
    joblib.dump(best_pipeline, full_model_path)

    metadata = {
        "model_name": best_name,
        "trained_at": datetime.now().isoformat(),
        "training_dataset": "kaggle_iot_soil_moisture.csv",
        "sample_count": len(clean_df),
        "features": list(X.columns),
        "target": "hours_to_drought",
        "metrics": {
            "r2_score": round(float(best_r2), 4),
            "mae_hours": round(float(best_mae), 2),
            "rmse_hours": round(float(best_rmse), 2)
        },
        "hyperparameters": {
            "scaler": "StandardScaler",
            "model": str(best_pipeline.named_steps["regressor"])
        }
    }

    with open(full_metadata_path, "w") as f:
        json.dump(metadata, f, indent=2)

    print(f"      Metadata saved to: {full_metadata_path}")
    print("=" * 60)
    print(" Training successfully completed!")
    print("=" * 60)
    return metadata


if __name__ == "__main__":
    train_and_export_model()
