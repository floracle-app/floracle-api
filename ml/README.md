# Floracle Machine Learning & Plant Disease Advisor Engine

The **Floracle ML & Advisor Engine** (`floracle-api/ml/`) powers live watering forecasts, automated monthly telemetry retraining from Supabase, and local Kaggle-trained plant stress & disease screening.

---

## 1. System Architecture

```
[ESP32 Hardware Sensors + Watering Logs]
           │
           ▼
[Spring Boot Backend (`floracle-api`)] ──> [Supabase PostgreSQL]
           │
           ├─ Watering Forecast (`PredictionService`, 30m cache + manual refresh)
           ├─ Care Status & Hardware Oracle Face (`VesselDataService`, `-127°C` fault sanitized)
           └─ Sensor Disease & Stress Advisor (`AdvisorService`)
           │
           ▼
[Python ML Microservice (`ml/service.py` on port 8082)]
  ├─ `floracle_soil_model.joblib` (`ExtraTreesRegressor`, monthly retrain from Supabase + Kaggle)
  ├─ `floracle_stress_model.joblib` (`RandomForestClassifier` on Kaggle sensor channels)
  ├─ `floracle_disease_risk_model.joblib` (`RandomForestClassifier` environmental pathogen risk)
  └─ `floracle_leaf_health_model.joblib` (`MobileNetV3-Small` + LogisticRegression leaf classifier)
           │
           ▼
[Expo / React Native Frontend (`floracle-`)]
  ├─ Dashboard countdown pills (`Water now`, `Water today`, `Water in Xd`)
  ├─ `NEXT WATERING` card (live recalculation + sync after `Mark as watered`)
  └─ `SENSOR DISEASE & STRESS ML` card (live screening + symptom analysis)
```

---

## 2. Quickstart & Tests

Install Python dependencies once inside `floracle-api`:
```bash
pip3 install scikit-learn pandas numpy joblib pg8000
```

Start the microservice alongside Spring Boot:
```bash
python3 ml/service.py 8082
```

Run the Python ML test suite:
```bash
cd ml
python3 -m unittest test_predictor.py test_advisor.py test_ml_pipeline.py test_disease_predictor.py test_retrain_pipeline.py
```

Run the automated monthly retrain check:
```bash
cd ml
python3 retrain_pipeline.py --respect-schedule
```

---

## 3. API Endpoints

### Spring Boot (`floracle-api` on `:8080`)
- `GET /api/predictions/vessel/{vesselId}` — returns cached prediction (`<30m`) or computes fresh prediction.
- `POST /api/predictions/vessel/{vesselId}/generate` — bypasses cache to run a fresh ML forecast immediately.
- `GET /api/vessels/{vesselId}/status` — returns care metrics (filtering `-127°C` DS18B20 faults cleanly for UI & hardware Oracle Face) + watering summary.
- `POST /api/vessels/{vesselId}/watered` — logs manual watering and refreshes watering prediction.
- `GET /api/advisor/vessel/{vesselId}/health-check` — live telemetry disease/stress screening.
- `POST /api/advisor/vessel/{vesselId}/diagnose` — multimodal telemetry + symptom + optional image diagnosis.
- `GET /api/ml/status` / `POST /api/ml/retrain` — model metadata, retraining history, and manual retrain trigger.

### Python Microservice (`ml/service.py` on `:8082`)
- `GET /health`, `GET /model/metadata`, `GET /disease/metadata`, `GET /retrain/status`
- `POST /predict`, `POST /diagnose`, `POST /retrain`, `POST /calibrate/sensor-sample`, `GET /simulate/<pot_size>/<days>`
