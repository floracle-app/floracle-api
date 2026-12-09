package com.floracle.floracleapi.service;

import com.floracle.floracleapi.alert.AlertRuleEvaluator;
import com.floracle.floracleapi.dto.PredictionResponseDto;
import com.floracle.floracleapi.dto.VesselCareStatusDto;
import com.floracle.floracleapi.dto.VesselCareStatusDto.MetricStatus;
import com.floracle.floracleapi.dto.VesselCareStatusDto.PredictionSummaryDto;
import com.floracle.floracleapi.dto.VesselDataDto;
import com.floracle.floracleapi.dto.VesselHistoryReadingDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.*;
import com.floracle.floracleapi.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class VesselDataService {
    private final VesselDataRepository vesselDataRepository;
    private final VesselSensorRepository vesselSensorRepository;
    private final VesselRepository vesselRepository;
    private final PlantRepository plantRepository;
    private final ZoneDataRepository zoneDataRepository;
    private final WateringPredictionRepository predictionRepository;
    private final PredictionService predictionService;

    @Autowired
    public VesselDataService(VesselDataRepository vesselDataRepository,
                             VesselSensorRepository vesselSensorRepository,
                             VesselRepository vesselRepository,
                             PlantRepository plantRepository,
                             ZoneDataRepository zoneDataRepository,
                             WateringPredictionRepository predictionRepository,
                             PredictionService predictionService) {
        this.vesselDataRepository = vesselDataRepository;
        this.vesselSensorRepository = vesselSensorRepository;
        this.vesselRepository = vesselRepository;
        this.plantRepository = plantRepository;
        this.zoneDataRepository = zoneDataRepository;
        this.predictionRepository = predictionRepository;
        this.predictionService = predictionService;
    }

    public List<VesselData> getAll(UUID vesselId) {
        return vesselDataRepository.findByVesselId(vesselId);
    }

    public VesselData saveVesselData(VesselData vesselData) {
        return vesselDataRepository.save(vesselData);
    }

    public void deleteVesselData(VesselData vesselData) {
        vesselDataRepository.delete(vesselData);
    }

    /** Resolves the vessel from the paired sensor and stamps the reading with the server time. */
    public VesselData createVesselData(VesselDataDto dto) {
        VesselData vesselData = VesselData.builder()
                .vesselId(findVesselId(dto.getSensorId()))
                .valTimestamp(LocalDateTime.now())
                .soilTemperature(dto.getSoilTemperature())
                .rawMoisture(dto.getRawMoisture())
                .moisturePercent(dto.getMoisturePercent())
                .build();
        return vesselDataRepository.save(vesselData);
    }

    /** Newest reading for the vessel the sensor is paired to, as a list of zero or one rows. */
    public List<VesselData> findLatestBySensor(String sensorId) {
        return vesselDataRepository.findFirstByVesselIdOrderByValTimestampDesc(findVesselId(sensorId))
                .map(List::of)
                .orElseGet(List::of);
    }

    private UUID findVesselId(String sensorId) {
        VesselSensor sensor = vesselSensorRepository.findById(sensorId)
                .orElseThrow(() -> new ResourceNotFound("Sensor not found: " + sensorId));
        if (sensor.getVessel() == null) {
            throw new ResourceNotFound("Sensor " + sensorId + " is not paired to a vessel");
        }
        return sensor.getVessel().getId();
    }

    /**
     * Retrieves historical sensor readings for dashboard line charts.
     * Combines vessel telemetry with ambient zone variables.
     */
    @Transactional(readOnly = true)
    public List<VesselHistoryReadingDto> getHistoricalReadings(UUID vesselId, int days) {
        vesselRepository.findById(vesselId)
                .orElseThrow(() -> new ResourceNotFound("Vessel not found: " + vesselId));

        LocalDateTime cutoff = LocalDateTime.now().minusDays(Math.max(1, days));
        List<VesselData> readings = vesselDataRepository
                .findByVesselIdAndValTimestampAfterOrderByValTimestampAsc(vesselId, cutoff);

        // If no readings in the requested window, fallback to all available readings
        if (readings.isEmpty()) {
            readings = vesselDataRepository.findByVesselId(vesselId);
            readings.sort(Comparator.comparing(VesselData::getValTimestamp));
        }

        List<VesselHistoryReadingDto> dtoList = new ArrayList<>();
        for (VesselData vd : readings) {
            dtoList.add(VesselHistoryReadingDto.builder()
                    .timestamp(vd.getValTimestamp())
                    .moisturePercent(vd.getMoisturePercent())
                    .rawMoisture(vd.getRawMoisture())
                    .soilTemperature(vd.getSoilTemperature())
                    .build());
        }
        return dtoList;
    }

    /**
     * Evaluates the latest telemetry against the plant's botanical limits.
     * Returns structured status badges: TOO_LOW, IDEAL, TOO_HIGH.
     * Intentionally non-read-only so missing/stale predictions can be generated and persisted.
     */
    public VesselCareStatusDto getVesselCareStatus(UUID vesselId) {
        Vessel vessel = vesselRepository.findById(vesselId)
                .orElseThrow(() -> new ResourceNotFound("Vessel not found: " + vesselId));

        Plant plant = null;
        if (vessel.getPlantId() != null) {
            plant = plantRepository.findById(vessel.getPlantId()).orElse(null);
        }

        Optional<VesselData> latestVesselData = vesselDataRepository
                .findFirstByVesselIdOrderByValTimestampDesc(vesselId);

        Optional<ZoneData> latestZoneData = Optional.empty();
        if (vessel.getZoneId() != null) {
            latestZoneData = zoneDataRepository.findFirstByZoneIdOrderByValTimestampDesc(vessel.getZoneId());
        }

        Optional<WateringPrediction> latestPrediction = predictionRepository
                .findFirstByVesselIdOrderByPredictedAtDesc(vesselId);

        // Evaluate moisture (strip physically impossible probe values)
        Integer rawMoistCur = latestVesselData.map(VesselData::getMoisturePercent).orElse(null);
        Integer moistCur = (rawMoistCur != null && rawMoistCur >= 0 && rawMoistCur <= 100) ? rawMoistCur : null;
        Integer moistMin = (plant != null && plant.getMoistureMin() != null) ? plant.getMoistureMin() : Integer.valueOf(25);
        Integer moistMax = (plant != null && plant.getMoistureMax() != null) ? plant.getMoistureMax() : Integer.valueOf(70);
        MetricStatus moistureStatus = evaluateMetric(moistCur, moistMin, moistMax, "%", "Moisture");

        // Evaluate temperature: ignore DS18B20 -127C (disconnected) / 85C reset faults so Oracle Face & UI fall back to zone temp
        Double soilTempCur = sanitizeTemp(latestVesselData.map(VesselData::getSoilTemperature).orElse(null));
        Double zoneTempCur = sanitizeTemp(latestZoneData.map(ZoneData::getAmbientTemperature).orElse(null));
        Double tempCur = soilTempCur != null ? soilTempCur : zoneTempCur;
        Integer tempMin = (plant != null && plant.getTempMin() != null) ? plant.getTempMin() : Integer.valueOf(15);
        Integer tempMax = (plant != null && plant.getTempMax() != null) ? plant.getTempMax() : Integer.valueOf(30);
        MetricStatus tempStatus = evaluateMetric(tempCur, tempMin, tempMax, "°C", "Temperature");

        // Evaluate light (zone)
        Double rawLuxCur = latestZoneData.map(ZoneData::getLux).orElse(null);
        Double luxCur = (rawLuxCur != null && rawLuxCur >= 0.0) ? rawLuxCur : null;
        Integer lightMin = (plant != null && plant.getLightMin() != null) ? plant.getLightMin() : Integer.valueOf(1000);
        Integer lightMax = (plant != null && plant.getLightMax() != null) ? plant.getLightMax() : Integer.valueOf(20000);
        MetricStatus lightStatus = evaluateMetric(luxCur, lightMin, lightMax, "lux", "Light");

        // Evaluate humidity (zone)
        Double rawHumCur = latestZoneData.map(ZoneData::getAmbientHumidity).orElse(null);
        Double humCur = (rawHumCur != null && rawHumCur >= 0.0 && rawHumCur <= 100.0) ? rawHumCur : null;
        Integer humMin = (plant != null && plant.getHumidityMin() != null) ? plant.getHumidityMin() : Integer.valueOf(40);
        Integer humMax = (plant != null && plant.getHumidityMax() != null) ? plant.getHumidityMax() : Integer.valueOf(80);
        MetricStatus humStatus = evaluateMetric(humCur, humMin, humMax, "%", "Humidity");

        // Overall status
        String overall = "OPTIMAL";
        if ("TOO_LOW".equals(moistureStatus.getStatus()) || "TOO_HIGH".equals(moistureStatus.getStatus()) ||
            "TOO_LOW".equals(tempStatus.getStatus()) || "TOO_HIGH".equals(tempStatus.getStatus())) {
            overall = "ATTENTION_NEEDED";
        }

        // Watering prediction summary (auto-generates via ML pipeline if missing)
        PredictionSummaryDto predSummary = buildPredictionSummary(vesselId, latestPrediction);

        return VesselCareStatusDto.builder()
                .vesselId(vessel.getId())
                .vesselLabel(vessel.getVesselLabel())
                .plantId(plant != null ? plant.getId() : null)
                .plantName(plant != null ? plant.getCommonName() : "Unknown Plant")
                .species(plant != null ? plant.getSpecies() : null)
                .lastReadingAt(latestVesselData.map(VesselData::getValTimestamp).orElse(null))
                .moisture(moistureStatus)
                .temperature(tempStatus)
                .light(lightStatus)
                .humidity(humStatus)
                .overallStatus(overall)
                .wateringPrediction(predSummary)
                .build();
    }

    private PredictionSummaryDto buildPredictionSummary(UUID vesselId,
                                                        Optional<WateringPrediction> latestPrediction) {
        if (latestPrediction.isPresent()) {
            WateringPrediction p = latestPrediction.get();
            boolean isStale = p.getPredictedAt() != null
                    && p.getPredictedAt().isBefore(java.time.LocalDateTime.now().minusMinutes(30));
            if (isStale) {
                PredictionSummaryDto refreshed = tryGeneratePredictionSummary(vesselId);
                if (refreshed != null) {
                    return refreshed;
                }
            }
            Long daysRemaining = null;
            if (p.getPredictedDate() != null) {
                daysRemaining = ChronoUnit.DAYS.between(LocalDate.now(), p.getPredictedDate());
            }
            return PredictionSummaryDto.builder()
                    .predictedDate(p.getPredictedDate() != null ? p.getPredictedDate().toString() : null)
                    .daysRemaining(daysRemaining)
                    .confidence(p.getConfidence() != null ? p.getConfidence().doubleValue() : null)
                    .status(resolvePredictionStatus(daysRemaining))
                    .build();
        }
        return tryGeneratePredictionSummary(vesselId);
    }

    private PredictionSummaryDto tryGeneratePredictionSummary(UUID vesselId) {
        try {
            PredictionResponseDto generated = predictionService.getLatestWateringPrediction(vesselId);
            if (generated == null) {
                return null;
            }
            Long daysRemaining = generated.getDaysRemaining();
            String status = generated.getStatus() != null
                    ? generated.getStatus()
                    : resolvePredictionStatus(daysRemaining);
            return PredictionSummaryDto.builder()
                    .predictedDate(generated.getPredictedDate() != null ? generated.getPredictedDate().toString() : null)
                    .daysRemaining(daysRemaining)
                    .confidence(generated.getConfidence() != null ? generated.getConfidence().doubleValue() : null)
                    .status(status)
                    .build();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private String resolvePredictionStatus(Long daysRemaining) {
        if (daysRemaining == null) {
            return "OPTIMAL";
        }
        if (daysRemaining <= 0) {
            return "NEEDS_WATER_NOW";
        }
        return daysRemaining == 1 ? "WATER_SOON" : "OPTIMAL";
    }

    private static Double sanitizeTemp(Double tempC) {
        if (tempC == null || Double.isNaN(tempC) || Double.isInfinite(tempC)) {
            return null;
        }
        return (tempC < AlertRuleEvaluator.MIN_VALID_TEMP_C || tempC > AlertRuleEvaluator.MAX_VALID_TEMP_C)
                ? null
                : tempC;
    }

    private MetricStatus evaluateMetric(Number current, Number min, Number max, String unit, String metricName) {
        if (current == null) {
            return MetricStatus.builder()
                    .current(null)
                    .min(min)
                    .max(max)
                    .status("UNKNOWN")
                    .label("No data")
                    .unit(unit)
                    .build();
        }

        double val = current.doubleValue();
        double minVal = min != null ? min.doubleValue() : Double.MIN_VALUE;
        double maxVal = max != null ? max.doubleValue() : Double.MAX_VALUE;

        String status;
        String label;

        if (val < minVal) {
            status = "TOO_LOW";
            label = "Moisture".equals(metricName) ? "Thirsty" : "Too low";
        } else if (val > maxVal) {
            status = "TOO_HIGH";
            label = "Moisture".equals(metricName) ? "Overwatered" : "Too high";
        } else {
            status = "IDEAL";
            label = "Moisture".equals(metricName) ? "Well watered" : "Optimal";
        }

        return MetricStatus.builder()
                .current(current)
                .min(min)
                .max(max)
                .status(status)
                .label(label)
                .unit(unit)
                .build();
    }
}
