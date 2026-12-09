# Floracle Kaggle Datasets & Validation Audit

This document tracks every Kaggle dataset evaluated for Floracle's ML pipelines, including empirical validation results, licensing, hardware compatibility notes, and why each dataset was adopted or rejected.

---

## 1. Watering Depletion Pipeline (`floracle_soil_model.joblib`)

| Dataset | Source | Samples | Features Used | Result & Notes |
|---|---|---:|---|---|
| **Kaggle IoT Soil Moisture** (`kaggle_iot_soil_moisture.csv`) | Kaggle IoT telemetry baseline | 1,560 | `pot_size_inches`, `soil_moisture_pct`, `soil_temp_c`, `ambient_temp_c`, `ambient_humidity`, `vpd`, `log_lux` -> `hours_to_drought` | Baseline calibration dataset covering 4–12 in pots and diurnal climate cycles. |
| **Live Supabase Hardware Telemetry** (`real_sensor_telemetry.csv`) | Katie & team ESP32/Arduino sensors (`vessel_data` + `zone_data` + `watering_event`) | 85+ hourly buckets (from 9,163 raw DB rows; grows monthly) | Same 7 engineered channels extracted from continuous multi-day physical drying cycles | `supabase_exporter.py` automatically strips DS18B20 `-127°C` faults, handles 10-bit & 12-bit ADC (`0-4095`), aggregates bursts to hourly medians, and rejects 16-min bench potentiometer tests. |

**Latest Combined Retrained Benchmark:**
- Winner: `ExtraTreesRegressor` (5-fold CV $R^2 = 0.9980$, Holdout $R^2 = 0.9983$, Overall MAE $= 1.39\text{ hrs}$, Real Hardware Subset MAE $= 0.22\text{ hrs}$).

---

## 2. Plant Disease, Stress & Leaf Health Datasets

| Dataset | Kaggle Ref | License | Size | Status | Why Selected / Rejected |
|---|---|---|---|---|---|
| **Plant Health Data** (`kaggle_plant_health_telemetry.csv`) | `ziya07/plant-health-data` | CC0: Public Domain | 1,200 rows | **ADOPTED** | Maps 1:1 to Floracle's exact 5 real sensor channels (`Soil_Moisture`, `Ambient_Temperature`, `Soil_Temperature`, `Humidity`, `Light_Intensity` + VPD). Achieves ~86.3% 5-fold CV accuracy without requiring dropped pH/NPK probes! Predicts `Healthy` / `Moderate Stress` / `High Stress`. |
| **Plant Disease Classification** (`kaggle_plant_disease_risk.csv`) | `turakut/plant-disease-classification` | CC0: Public Domain | 10,000 rows | **ADOPTED** | Simulates environmental fungal/pathogen infection risk from `temperature`, `humidity`, and wetness (`disease_present` 0/1). Empirically verified signal (`~79.5%+` CV without pH). |
| **Indoor Plant Leaf Health Dataset** | `gauravsaklani00/indoor-plant-leaf-health-dataset` | CC BY-SA 4.0 | 914 images (563 healthy, 351 unhealthy) | **ADOPTED** (Vision) | Directly matches indoor houseplants (`healthy` vs `unhealthy` leaves). Raw images stay gitignored; `MobileNetV3-Small` + LogisticRegression head (`floracle_leaf_health_model.joblib`, ~20 KB) achieves **98.71% 5-fold CV accuracy & 0.9993 ROC-AUC** across combined 1,005 images! |
| **Houseplant Health Classification Dataset** | `tarieretimitimi/houseplant-health-classification-dataset` | CC BY-SA 4.0 | 91 images (67 healthy, 24 unhealthy) | **ADOPTED** (Vision) | Real-world photos from NY/NJ nurseries & home houseplants paired into vision training. |
| **Indoor Plant Disease Detection Dataset** | `abdulahad0296/indoor-plant-disease-detection-dataset` | CC BY 4.0 | ~3.7 GB | **CATALOGED (Future Multi-Class Expansion)** | Multi-class indoor disease classes matching Floracle species (*Spider Plant Fungal Leaf Spot / Tip Necrosis*, *Money Plant Bacterial Wilt*, *Snake Plant Anthracnose*). Cataloged for optional GPU fine-tuning due to multi-GB image size. |
| **Indoor Plant Health & Growth Dataset** | `souvikrana17/indoor-plant-health-and-growth-dataset` | CC BY 4.0 | 1,000 rows | **REJECTED** | Empirical audit showed near-zero correlation (`r = 0.0036` with soil moisture) — labels were uniformly random, failing validation criteria. |
