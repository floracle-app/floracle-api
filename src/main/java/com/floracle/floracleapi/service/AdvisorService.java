package com.floracle.floracleapi.service;

import com.floracle.floracleapi.APIclients.MlPredictionClient;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Plant;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.VesselData;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.repository.PlantRepository;
import com.floracle.floracleapi.repository.VesselDataRepository;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.ZoneDataRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Bundles real-time vessel telemetry, zone ambient conditions, and plant limits
 * to execute Kaggle ML plant stress, disease risk, and leaf photo diagnostics.
 */
@Service
public class AdvisorService {

    private static final int MAX_DIAGNOSIS_READINGS = 300;

    private final VesselRepository vessels;
    private final PlantRepository plants;
    private final VesselDataRepository vesselData;
    private final ZoneDataRepository zoneData;
    private final MlPredictionClient mlClient;

    public AdvisorService(
            VesselRepository vessels,
            PlantRepository plants,
            VesselDataRepository vesselData,
            ZoneDataRepository zoneData,
            MlPredictionClient mlClient) {
        this.vessels = vessels;
        this.plants = plants;
        this.vesselData = vesselData;
        this.zoneData = zoneData;
        this.mlClient = mlClient;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> diagnoseVessel(UUID vesselId, String observation, String imageBase64) {
        Vessel vessel = vessels.findById(vesselId)
                .orElseThrow(() -> new ResourceNotFound("Vessel not found: " + vesselId));

        Plant plant = vessel.getPlantId() != null
                ? plants.findById(vessel.getPlantId()).orElse(null)
                : null;
        String plantName = plant != null && plant.getCommonName() != null
                ? plant.getCommonName()
                : (vessel.getVesselLabel() != null ? vessel.getVesselLabel() : "Houseplant");

        LocalDateTime cutoff = LocalDateTime.now().minusDays(7);
        List<VesselData> rawVessel = vesselData
                .findByVesselIdAndValTimestampAfterOrderByValTimestampAsc(vesselId, cutoff);
        if (rawVessel.isEmpty()) {
            rawVessel = new ArrayList<>(vesselData.findByVesselId(vesselId));
            rawVessel.sort(Comparator.comparing(VesselData::getValTimestamp));
        }

        List<ZoneData> rawZone = Collections.emptyList();
        if (vessel.getZoneId() != null) {
            rawZone = zoneData.findByZoneIdAndValTimestampAfterOrderByValTimestampAsc(vessel.getZoneId(), cutoff);
            if (rawZone.isEmpty()) {
                rawZone = new ArrayList<>(zoneData.findByZoneId(vessel.getZoneId()));
                rawZone.sort(Comparator.comparing(ZoneData::getValTimestamp));
            }
        }

        VesselData latestV = rawVessel.isEmpty() ? null : rawVessel.get(rawVessel.size() - 1);
        ZoneData latestZ = rawZone.isEmpty() ? null : rawZone.get(rawZone.size() - 1);

        // Sanitize DS18B20 -127C / 85C probe glitches and out-of-bounds readings before disease ML inference
        Double safeSoilTemp = (latestV != null && latestV.getSoilTemperature() > -10.0 && latestV.getSoilTemperature() < 60.0)
                ? latestV.getSoilTemperature()
                : null;
        Double zoneTemp = (latestZ != null && latestZ.getAmbientTemperature() >= -40.0 && latestZ.getAmbientTemperature() <= 80.0)
                ? latestZ.getAmbientTemperature()
                : null;
        double ambTemp = zoneTemp != null ? zoneTemp : (safeSoilTemp != null ? safeSoilTemp + 1.2 : 22.0);
        double humidity = (latestZ != null && latestZ.getAmbientHumidity() >= 0.0 && latestZ.getAmbientHumidity() <= 100.0)
                ? latestZ.getAmbientHumidity()
                : 50.0;
        double lux = (latestZ != null && latestZ.getLux() >= 0.0) ? latestZ.getLux() : 3000.0;
        double moisture = (latestV != null && latestV.getMoisturePercent() >= 0 && latestV.getMoisturePercent() <= 100)
                ? latestV.getMoisturePercent()
                : 50.0;

        Map<String, Object> sensorSummary = new LinkedHashMap<>();
        sensorSummary.put("moisture", moisture);
        sensorSummary.put("temperature", ambTemp);
        sensorSummary.put("soil_temp", safeSoilTemp != null ? safeSoilTemp : ambTemp - 1.2);
        sensorSummary.put("humidity", humidity);
        sensorSummary.put("lux", lux);

        Map<String, Object> limits = new LinkedHashMap<>();
        limits.put("moisture_min", plant != null && plant.getMoistureMin() != null ? plant.getMoistureMin() : 25);
        limits.put("moisture_max", plant != null && plant.getMoistureMax() != null ? plant.getMoistureMax() : 70);
        limits.put("temp_min", plant != null && plant.getTempMin() != null ? plant.getTempMin() : 18);
        limits.put("temp_max", plant != null && plant.getTempMax() != null ? plant.getTempMax() : 28);
        limits.put("humidity_min", plant != null && plant.getHumidityMin() != null ? plant.getHumidityMin() : 40);

        List<VesselData> sampled = PredictionService.downsample(rawVessel, MAX_DIAGNOSIS_READINGS);
        List<Map<String, Object>> readingPayloads = new ArrayList<>(sampled.size());
        for (VesselData vd : sampled) {
            readingPayloads.add(Map.of(
                    "recorded_at", vd.getValTimestamp().toString(),
                    "soil_moisture", vd.getMoisturePercent()
            ));
        }

        Map<String, Object> requestBody = new LinkedHashMap<>();
        requestBody.put("plant_name", plantName);
        requestBody.put("observation", observation != null ? observation : "");
        requestBody.put("sensor_summary", sensorSummary);
        requestBody.put("plant_limits", limits);
        requestBody.put("vessel_readings", readingPayloads);
        if (imageBase64 != null && !imageBase64.isBlank()) {
            requestBody.put("image_base64", imageBase64);
        }

        Optional<Map<String, Object>> mlResult = mlClient.diagnosePlant(requestBody);
        if (mlResult.isPresent()) {
            return mlResult.get();
        }

        // Fallback if ML microservice is offline
        int mMin = ((Number) limits.get("moisture_min")).intValue();
        int mMax = ((Number) limits.get("moisture_max")).intValue();
        String fallbackDiagnosis = moisture < mMin
                ? "Moisture deficit detected on " + plantName + "."
                : (moisture > mMax
                ? "High moisture / potential root stress detected on " + plantName + "."
                : plantName + " telemetry is within normal thresholds.");
        return Map.of(
                "plant_name", plantName,
                "observation", observation != null ? observation : "",
                "diagnosis", fallbackDiagnosis,
                "urgency", (moisture < mMin || moisture > mMax) ? "MODERATE" : "LOW",
                "provider", "JAVA_FALLBACK_OFFLINE"
        );
    }
}
