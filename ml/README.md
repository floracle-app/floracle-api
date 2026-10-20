# Floracle Machine Learning & Predictive Analytics Engine

The **Floracle ML Engine** delivers intelligent, real-time watering forecasts by dynamically modeling capacitive soil moisture depletion curves, environmental evapotranspiration, pot geometry, and botanical thresholds.

---

## 1. System Architecture

```
[Katie's Microcontroller / ESP32]
           │
           │ Sensor Telemetry (soil moisture, lux, temp, humidity)
           ▼
[Spring Boot Backend (`floracle-api`)]
           │
           ▼
[Supabase Cloud Database (PostgreSQL)]
           │
           │ Partitioned Readings (`vessel_reading`, `zone_reading`)
           ▼
[Floracle ML Engine (`floracle-ml`)]
           │
           │ 1. Inflection / Watering Peak Detection
           │ 2. Ordinary Least Squares (OLS) Depletion Regression
           │ 3. Ambient Transpiration Multiplier Adjustment
           │ 4. Extrapolation to Plant Minimum Moisture Threshold
           ▼
[Output: `watering_prediction` Table & REST API]
           │
           ▼
[Muhammad's Frontend Dashboard]
Displays: "Next watering in 3 days (Oct 22) • 94% confidence"
```

---

## 2. Mathematical Modeling

### Two-Tier Hybrid Architecture

1. **Tier 1: Cold-Start Environmental Heuristic (Data $< 24$ hours)**
   * When a plant or sensor is newly onboarded, historical regression is not yet available.
   * Uses botanical baseline (`plant.watering_benchmark_days`) scaled by pot geometry:
     $$\text{Interval}_{\text{days}} = \text{Benchmark} \times \left(\frac{\text{vessel\_size}}{8}\right)^{0.35} \times \frac{1}{E_{\text{multiplier}}}$$
   * Returns a baseline confidence score of `0.65`.

2. **Tier 2: Dynamic Time-Series Depletion Regression (Data $\ge 24$ hours)**
   * **Watering Event Detection:** Scans for positive moisture jumps ($\ge +12\%$) and isolates only the active drying cycle.
   * **OLS Slope Calculation:** Fits $\frac{\Delta M}{\Delta t}$ (% per hour) across the cycle.
   * **Environmental Multiplier ($E_{\text{multiplier}}$):**
     $$E_{\text{multiplier}} = 1.0 + 0.025 \cdot (\text{temp}_{\text{avg}} - 21) + 0.015 \cdot (50 - \text{humidity}_{\text{avg}}) + 0.05 \cdot \left(\frac{\text{lux}_{\text{avg}}}{5000}\right)$$
   * **Depletion Time Calculation:**
     $$H_{\text{remaining}} = \frac{M_{\text{current}} - M_{\text{min}}}{\left|\text{slope}\right| \cdot E_{\text{multiplier}}}$$
   * **Confidence Score:** Derived from regression $R^2$ fit and telemetry density ($0.70 - 0.98$).

---

## 3. Quickstart & Testing

### Running Unit & Integration Tests
```bash
cd floracle-ml
python3 test_predictor.py
```

### Running the Microservice
```bash
cd floracle-ml
python3 service.py 8082
```

### Test Simulation Endpoint
Visit or curl:
```bash
curl http://localhost:8082/simulate/8/3.5
```
Returns a complete real-time prediction for an 8-inch pot over 3.5 days of telemetry.

---

## 4. API Endpoints

### Spring Boot (`floracle-api`)
* `GET /api/predictions/vessel/{vesselId}`: Returns latest active prediction.
* `GET /api/predictions/vessel/{vesselId}/history`: Returns historical predictions.
* `POST /api/predictions`: Ingests a new prediction.

### Python ML Microservice (`floracle-ml`)
* `GET /health`: Health status.
* `POST /predict`: Computes prediction from sensor payload.
* `GET /simulate/<pot_size>/<days>`: Generates synthetic drying telemetry and executes prediction.
