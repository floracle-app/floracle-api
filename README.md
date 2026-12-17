# Floracle Backend API & Machine Learning Engine

Spring Boot REST API and Python Scikit-Learn microservice powering **Floracle**, an IoT plant health monitoring and care prediction platform. This service ingests live telemetry from ESP32 vessel and zone sensors, persists user, plant, and time-series data in Supabase PostgreSQL, evaluates alerts and push notifications, and serves machine-learning watering forecasts and plant disease diagnostics to the Expo mobile and web clients.

> Associated repositories: [Mobile App (`floracle-`)](https://github.com/floracle-app/floracle-) · [Database Migrations (`floracle-database`)](https://github.com/floracle-app/floracle-database) · [Sensor Firmware (`arduino-sketches`)](https://github.com/floracle-app/arduino-sketches)

## Contents

- [Architecture & Technologies](#architecture--technologies)
- [Setup & Hosting (`main` Branch)](#setup--hosting-main-branch)
- [Machine Learning & Plant Disease Advisor](#machine-learning--plant-disease-advisor)
- [REST API Endpoints](#rest-api-endpoints)
- [Testing](#testing)
- [Repository Layout](#repository-layout)
- [Authors & Citations](#authors--citations)

---

## Architecture & Technologies

```mermaid
flowchart LR
    sensors["ESP32 Vessel & Zone Nodes"] -- "POST telemetry JSON" --> api["Spring Boot API (:8080)"]
    app["Floracle Mobile / Web App"] -- "HTTPS / REST" --> api
    api <-- "JPA / JDBC" --> db[("Supabase PostgreSQL")]
    api <-- "Token verify" --> auth["Supabase Auth (Email + Google OAuth)"]
    api -- "Plant ID / Health / Care / Weather" --> ext["Pl@ntNet · Kindwise · Open Plantbook · Open-Meteo"]
    api <-- "HTTP JSON (:8082)" --> ml["Python ML & Advisor Service (ml/service.py)"]
```

| Layer | Technologies |
|---|---|
| Core Backend | Java 25, Spring Boot 4.1.1, Spring Data JPA, Spring Security (`BCryptPasswordEncoder`), Maven Wrapper (`./mvnw`) |
| Database & Auth | PostgreSQL on Supabase, `spring-dotenv`, Supabase Auth (`/auth/v1/user` verification for Google OAuth 2.0) |
| Machine Learning | Python 3.11+, `scikit-learn`, `pandas`, `numpy`, `joblib`, `pg8000` (optional `torch`/`torchvision`/`Pillow` for local leaf vision fallback) |
| External Integrations | Open Plantbook (species care baselines), Open-Meteo (local weather + forecast), Pl@ntNet (photo ID), Kindwise `plant.health` (leaf diagnosis), Expo Push (`AlertPushNotifier`) |

---

## Setup & Hosting (`main` Branch)

Production/server deployments track **`main`** in `floracle-api`. Running the full backend requires both the **Spring Boot API** (port `8080` or `APP_PORT`) and the **Python ML microservice** (`ml/service.py` on port `8082`).

### 1. Prerequisites

- **Java 25** (Maven wrapper `./mvnw` is included)
- **Python 3.11+** with ML dependencies:

```bash
pip3 install scikit-learn pandas numpy joblib pg8000
```

*(Optional for local PyTorch leaf-vision fallback in `ml/disease_predictor.py`: `pip3 install torch torchvision Pillow`.)*

### 2. Environment Configuration

Create an untracked `.env.properties` in the repo root (or provide the equivalent environment variables in your server host), matching [`.env.example`](.env.example):

```properties
APP_URL=<public or local base url>
APP_PORT=8080
ADDRESS=0.0.0.0

DB_URL=jdbc:postgresql://<supabase-host>
DB_PORT=6543
DB_USERNAME=<postgres user, e.g. postgres.<project-ref>>
DB_PASSWORD=<db password>

OPENPLANTBOOK_CLIENT_ID=<openplantbook client id>
OPENPLANTBOOK_CLIENT_SECRET=<openplantbook client secret>
PLANTNET_API_KEY=<plantnet api key>
kindwise.api-key=<kindwise api key>
```

Optional runtime overrides:

| Property / Env Var | Default | Purpose |
|---|---|---|
| `ml.service.url` | `http://localhost:8082` | Base URL where `ml/service.py` listens |
| `supabase.url` | Parsed from `DB_USERNAME` / `DB_URL` or project default | Supabase project URL for Google OAuth verification |
| `supabase.anon-key` | Project publishable key fallback | Supabase API key sent on `/auth/v1/user` verification |
| `floracle.alerts.morning-hour` | `8` | Start of Morning push window (`America/New_York`) |
| `floracle.alerts.evening-hour` | `18` | Start of Night push window (`America/New_York`) |
| `floracle.alerts.timezone` | `America/New_York` | Timezone for scheduled alert window checks |
| `floracle.ml.auto-retrain.enabled` | `true` | Enables Spring `@Scheduled` monthly ML retraining |
| `FLORACLE_AUTO_RETRAIN` | `true` | Enables Python service's daily catch-up check for monthly retraining |

> **CORS:** `CorsConfig.java` restricts browser origins to the configured hosted frontend origin and `http://localhost:8081`. Note that `.env.properties` and secrets files are gitignored; do not edit `src/main/resources/application.properties` directly without coordinating with the team.

### 3. Start Both Backend Services

```bash
# Terminal 1: Python ML & Disease Advisor microservice (port 8082)
python3 ml/service.py 8082

# Terminal 2: Spring Boot REST API
./mvnw spring-boot:run
```

If `ml/service.py` is temporarily unavailable, `MlPredictionClient` times out cleanly (`1.5s` connect / `3s` read) and `PredictionService` falls back to analytical watering estimates so core app routes stay responsive.

---

## Machine Learning & Plant Disease Advisor

Floracle's machine learning subsystem lives in [`ml/`](ml/) and exposes predictions through Spring Boot's [`MlPredictionClient`](src/main/java/com/floracle/floracleapi/APIclients/MlPredictionClient.java), [`PredictionService`](src/main/java/com/floracle/floracleapi/service/PredictionService.java), [`AdvisorService`](src/main/java/com/floracle/floracleapi/service/AdvisorService.java), and [`MlOpsController`](src/main/java/com/floracle/floracleapi/controller/MlOpsController.java). It powers the Expo mobile app's **Home countdown pills** (`Water now`, `Water today`, `Water in Xd`), **Next Watering** card (`Mark as watered` live recalculation), and **Diagnostics** (`SENSOR DISEASE & STRESS ML`) screen.

### 1. Predictive Watering Engine (`floracle_soil_model.joblib`)

- **Model & Hybrid Two-Tier Design ([`ml/predictor.py`](ml/predictor.py)):**
  - **Tier 1 (Cold Start):** When a newly added vessel lacks enough drying history, uses botanical defaults (`watering_benchmark_days`, moisture thresholds), pot diameter, and ambient zone conditions.
  - **Tier 2 (`ExtraTreesRegressor` + Active Time-Series Regression):** Blends a trained Scikit-Learn `ExtraTreesRegressor` (`StandardScaler` + 120-tree ensemble, `max_depth=12`) with ordinary least-squares exponential/linear decay from the plant's live telemetry and most recent `Mark as watered` event.
- **Engineered Features (7 inputs):** `pot_size_inches`, `soil_moisture_pct`, `soil_temp_c`, `ambient_temp_c`, `ambient_humidity`, vapor pressure deficit (`vpd`), and `log_lux`.
- **Training Data & Accuracy ([`ml/model_metadata.json`](ml/model_metadata.json)):**
  - Trained on **1,645 samples**: 1,560 Kaggle IoT soil moisture baseline rows (`kaggle_iot_soil_moisture.csv`) combined with 85 hourly cleaned drying-cycle buckets exported from real ESP32 hardware in Supabase (`real_sensor_telemetry.csv`, weighted `4.5x`).
  - Benchmark performance: **5-fold CV $R^2 = 0.9980$**, holdout **$R^2 = 0.9983$**, overall **MAE = 1.39 hours**, and **0.22 hours MAE** on the real-hardware holdout subset (beating `Ridge` at 9.54 hrs MAE and `RandomForestRegressor` at 2.82 hrs MAE).
- **Caching & Live Recalculation:** `PredictionService` caches forecasts for 30 minutes (`GET /api/predictions/vessel/{vesselId}`) and computes fresh forecasts on demand (`POST /api/predictions/vessel/{vesselId}/generate`) or automatically after `POST /api/vessels/{id}/watered`.

### 2. Sensor Disease, Stress & Leaf Health Advisor (`PlantHealthAdvisor`)

Working alongside Kindwise photo diagnosis (`POST /api/vessels/{vesselId}/health-check`), the ML advisor in [`ml/disease_predictor.py`](ml/disease_predictor.py) and [`ml/advisor.py`](ml/advisor.py) screens live vessel and zone telemetry:

| Model Artifact | Algorithm | Kaggle Dataset | Input Channels | Validation Metrics |
|---|---|---|---|---|
| `floracle_stress_model.joblib` | `RandomForestClassifier` | `ziya07/plant-health-data` (1,200 rows) | `soil_moisture_pct`, `ambient_temp_c`, `soil_temp_c`, `ambient_humidity`, `vpd`, `log_lux`, `temp_diff_c` | **87.92%** 5-fold CV accuracy, **85.42%** test accuracy (`Healthy` / `Moderate Stress` / `High Stress`) |
| `floracle_disease_risk_model.joblib` | `RandomForestClassifier` | `turakut/plant-disease-classification` (10,000 rows) | `ambient_temp_c`, `ambient_humidity`, `soil_moisture_pct`, `vpd` | **0.7354** CV ROC-AUC, **0.7575** test ROC-AUC (`Low Pathogen Risk` / `Elevated Disease Risk`) |
| `floracle_leaf_health_model.joblib` | `MobileNetV3-Small` + `LogisticRegression` | `gauravsaklani00/indoor-plant-leaf-health-dataset` + `tarieretimitimi/houseplant-health-classification-dataset` (1,005 images) | 1024-d leaf image embeddings | **98.63%** CV accuracy, **98.51%** test accuracy, **0.9965** test ROC-AUC (`Healthy Leaf` / `Unhealthy / Diseased Leaf`) |

In addition, [`ml/disease_predictor.py`](ml/disease_predictor.py) inspects multi-day moisture-uptake curves for root-rot, overwatering, or hydrophobic-soil patterns, and [`ml/advisor.py`](ml/advisor.py) combines optional user symptom observations (and optional `GEMINI_API_KEY` / `OPENAI_API_KEY` synthesis) with a deterministic offline care matrix fallback.

### 3. Telemetry Sanitization & Automated Monthly Retraining

- **Sensor Fault Filtering:** Disconnected DS18B20 temperature probes emit `-127°C`. [`VesselDataService`](src/main/java/com/floracle/floracleapi/service/VesselDataService.java), [`AdvisorService`](src/main/java/com/floracle/floracleapi/service/AdvisorService.java), and [`ml/supabase_exporter.py`](ml/supabase_exporter.py) sanitize impossible readings (`<= -10°C` or `>= 60°C` on soil probes) before ML inference, status charts, and Zone Oracle Face evaluation. [`ml/data_cleaner.py`](ml/data_cleaner.py) also handles 10-bit/12-bit ADC moisture conversion and bench-test burst filtering.
- **Automated Monthly Retraining & Validation Gate ([`ml/retrain_pipeline.py`](ml/retrain_pipeline.py)):**
  - Triggered by Spring's `@Scheduled` [`MlRetrainingJob`](src/main/java/com/floracle/floracleapi/service/MlRetrainingJob.java) (`0 0 3 1 * *`), GitHub Actions [`.github/workflows/monthly-ml-retrain.yml`](.github/workflows/monthly-ml-retrain.yml), the Python catch-up scheduler in `ml/service.py`, manually via `POST /api/ml/retrain`, or via CLI (`cd ml && python3 retrain_pipeline.py --respect-schedule`).
  - Exports newly logged real telemetry from Supabase, retrains candidate regressors (`Ridge`, `RandomForestRegressor`, `ExtraTreesRegressor`), enforces accuracy/MAE promotion gates before overwriting `floracle_soil_model.joblib`, archives prior models, updates [`ml/retraining_history.json`](ml/retraining_history.json), and hot-reloads the model in memory without restarting the service.

### 4. Dataset Validation & Audit

Every dataset evaluated for Floracle's ML pipelines was checked for sensor-channel compatibility and empirical signal:

| Dataset | Source / Kaggle Ref | License & Size | Status | Notes |
|---|---|---|---|---|
| Kaggle IoT Soil Moisture (`kaggle_iot_soil_moisture.csv`) | Kaggle IoT telemetry baseline | 1,560 rows | **ADOPTED** | Baseline calibration covering 4-12 in pots and diurnal cycles. |
| Live Hardware Telemetry (`real_sensor_telemetry.csv`) | ESP32 sensors (`vessel_data` + `zone_data` + `watering_event`) | 85+ hourly buckets (from 9,163 raw DB rows; grows monthly) | **ADOPTED** | Auto-exported via `supabase_exporter.py` (strips `-127°C` faults, handles 10/12-bit ADC, rejects bench test bursts). |
| Plant Health Data (`kaggle_plant_health_telemetry.csv`) | `ziya07/plant-health-data` | CC0, 1,200 rows | **ADOPTED** | Maps directly to Floracle's 5 physical sensor channels + VPD (`Healthy` / `Moderate Stress` / `High Stress`). |
| Plant Disease Classification (`kaggle_plant_disease_risk.csv`) | `turakut/plant-disease-classification` | CC0, 10,000 rows | **ADOPTED** | Environmental fungal/pathogen risk from temperature, humidity, and moisture. |
| Indoor Plant Leaf Health Dataset | `gauravsaklani00/indoor-plant-leaf-health-dataset` | CC BY-SA 4.0, 914 images (563 healthy, 351 unhealthy) | **ADOPTED (Vision)** | Indoor houseplant leaf imagery paired with `MobileNetV3-Small` + `LogisticRegression` head (raw images gitignored). |
| Houseplant Health Classification | `tarieretimitimi/houseplant-health-classification-dataset` | CC BY-SA 4.0, 91 images (67 healthy, 24 unhealthy) | **ADOPTED (Vision)** | Real-world NY/NJ nursery and home houseplant leaf images merged into vision training. |
| Indoor Plant Disease Detection | `abdulahad0296/indoor-plant-disease-detection-dataset` | CC BY 4.0, ~3.7 GB | **CATALOGED** | Multi-class fungal/bacterial houseplant dataset cataloged for future GPU fine-tuning. |
| Indoor Plant Health & Growth | `souvikrana17/indoor-plant-health-and-growth-dataset` | CC BY 4.0, 1,000 rows | **REJECTED** | Empirical audit showed near-zero correlation (`r = 0.0036`) with soil moisture (random labels). |

### 5. ML & Advisor Endpoints

**Spring Boot API (`:8080`):**
- `GET /api/predictions/vessel/{vesselId}` - Cached watering prediction (`<30 min`) or fresh ML calculation
- `POST /api/predictions/vessel/{vesselId}/generate` - Force fresh watering prediction
- `GET /api/predictions/vessel/{vesselId}/history` & `POST /api/predictions` - Stored prediction history
- `GET /api/advisor/vessel/{vesselId}/health-check` - Telemetry-only sensor stress & disease screening
- `POST /api/advisor/vessel/{vesselId}/diagnose` - Telemetry + symptom note + optional base64 photo diagnosis
- `POST /api/advisor/vessel/{vesselId}/diagnose-image` - Multipart leaf image + telemetry diagnosis
- `GET /api/ml/status` & `POST /api/ml/retrain` - Inspect loaded models/retraining history and trigger retraining

**Python ML Microservice (`:8082`):**
- `GET /health`, `GET /model/metadata`, `GET /disease/metadata`, `GET /retrain/status`, `GET /simulate/{pot_size}/{days}`
- `POST /predict`, `POST /diagnose` (`/advisor`, `/diagnose/image`), `POST /retrain`, `POST /calibrate/sensor-sample` (`/calibrate`)

---

## REST API Endpoints

| Area | Controller | Key Endpoints |
|---|---|---|
| Users & Auth | `UserController`, `UserNotificationController`, `UserPushTokenController` | `POST /api/users/create`, `POST /api/users/login`, `POST /api/users/oauth/supabase`, `GET /api/users/{id}`, `PATCH /api/users/{id}/units`, `PATCH /api/users/{id}/password`, `GET/PATCH /api/users/{id}/notifications`, `PUT/DELETE /api/users/{id}/push-token` |
| Zones & Room Data | `ZoneController` | `POST /api/zones/create`, `PUT /api/zones/{zoneId}/sensor`, `GET /api/zones/user/{userId}`, `POST /api/zones/update`, `GET /api/zones/getData/{id}`, `GET /api/zones/getData/sensor/{sensorId}` |
| Vessels & Watering | `VesselController`, `WateringEventController` | `POST /api/vessels/create`, `DELETE /api/vessels/{id}`, `PUT /api/vessels/{id}/zone`, `GET /api/vessels/zone/{zoneId}`, `GET /api/vessels/{id}`, `POST /api/vessels/update`, `GET /api/vessels/getData/{id}`, `GET /api/vessels/getData/sensor/{sensorId}`, `GET /api/vessels/{id}/history`, `GET /api/vessels/{id}/status`, `POST /api/vessels/{id}/watered`, `GET /api/vessels/{id}/waterings` |
| Alerts | `AlertController` | `GET /api/alerts`, `GET /api/alerts/{id}`, `PATCH /api/alerts/{id}/resolve`, `POST /api/alerts/check`, `POST /api/alerts/evaluate` |
| Plants, Health & Weather | `PlantController`, `PlantBrowseController`, `PlantIdentifyController`, `PlantLookupController`, `PlantHealthController`, `WeatherController`, `ClimateController` | `POST/GET/DELETE /api/plants/...`, `GET /api/plants/browse`, `POST /api/plants/identify`, `GET /api/plant-lookup/search`, `GET /api/plant-lookup/{pid}`, `POST /api/vessels/{vesselId}/health-check`, `GET /api/weather`, `GET /api/climate/get-climate/{zip}` |
| ML & Advisor | `PredictionController`, `AdvisorController`, `MlOpsController` | See [ML & Advisor Endpoints](#5-ml--advisor-endpoints) |

---

## Testing

```bash
# Run Spring Boot JUnit tests (147 tests)
./mvnw test

# Run Python ML & Advisor unit tests (26 tests)
cd ml && python3 -m unittest test_predictor.py test_advisor.py test_ml_pipeline.py test_disease_predictor.py test_retrain_pipeline.py
```

---

## Repository Layout

- `src/main/java/com/floracle/floracleapi/` - Spring Boot controllers, services, JPA models, repositories, alert rules, push notifications, and external API clients
- `src/test/java/com/floracle/floracleapi/` - JUnit 5 & Mockito unit/controller tests
- `ml/` - Python ML microservice (`service.py`), watering & disease predictors, retraining pipeline, serialized `.joblib` models, Kaggle/telemetry CSVs, and ML tests
- `.github/workflows/monthly-ml-retrain.yml` - Automated monthly ML retraining GitHub Action

---

## Authors & Citations

- **Team:** Kathleen (Katie) Wims, Sahil Kamal, Darianne Ramos, Muhammad Munim (CSC 490 Senior Project)
- **Citations & Frameworks:** Spring Boot, PostgreSQL / Supabase Auth (Google OAuth 2.0), Expo Push Service, Open Plantbook, Open-Meteo, Pl@ntNet, Kindwise `plant.health`, `scikit-learn`, `MobileNetV3-Small`, and Kaggle datasets (`ziya07/plant-health-data`, `turakut/plant-disease-classification`, `gauravsaklani00/indoor-plant-leaf-health-dataset` CC BY-SA 4.0, `tarieretimitimi/houseplant-health-classification-dataset` CC BY-SA 4.0, and IoT Soil Moisture telemetry).
