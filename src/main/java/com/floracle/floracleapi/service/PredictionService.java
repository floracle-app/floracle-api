package com.floracle.floracleapi.service;

import com.floracle.floracleapi.APIclients.MlPredictionClient;
import com.floracle.floracleapi.APIclients.MlPredictionClient.*;
import com.floracle.floracleapi.dto.PredictionResponseDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.*;
import com.floracle.floracleapi.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class PredictionService {

    public static final UUID WATERING_PREDICTION_TYPE_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final long CACHE_MINUTES = 30;
    private static final int MAX_VESSEL_READINGS = 400;
    private static final int MAX_ZONE_READINGS = 100;

    private final WateringPredictionRepository predictionRepository;
    private final VesselRepository vesselRepository;
    private final PlantRepository plantRepository;
    private final VesselDataRepository vesselDataRepository;
    private final ZoneDataRepository zoneDataRepository;
    private final MlPredictionClient mlPredictionClient;
    private final WateringEventRepository wateringEventRepository;

    public PredictionService(WateringPredictionRepository predictionRepository,
                             VesselRepository vesselRepository,
                             PlantRepository plantRepository,
                             VesselDataRepository vesselDataRepository,
                             ZoneDataRepository zoneDataRepository,
                             MlPredictionClient mlPredictionClient) {
        this(predictionRepository, vesselRepository, plantRepository,
                vesselDataRepository, zoneDataRepository, mlPredictionClient, null);
    }

    @Autowired
    public PredictionService(WateringPredictionRepository predictionRepository,
                             VesselRepository vesselRepository,
                             PlantRepository plantRepository,
                             VesselDataRepository vesselDataRepository,
                             ZoneDataRepository zoneDataRepository,
                             MlPredictionClient mlPredictionClient,
                             WateringEventRepository wateringEventRepository) {
        this.predictionRepository = predictionRepository;
        this.vesselRepository = vesselRepository;
        this.plantRepository = plantRepository;
        this.vesselDataRepository = vesselDataRepository;
        this.zoneDataRepository = zoneDataRepository;
        this.mlPredictionClient = mlPredictionClient;
        this.wateringEventRepository = wateringEventRepository;
    }

    /**
     * Returns the latest watering prediction for a vessel.
     * Reuses a recent prediction (< 30 mins old) if present; otherwise generates and persists a fresh one.
     */
    public PredictionResponseDto getLatestWateringPrediction(UUID vesselId) {
        Optional<WateringPrediction> cached = predictionRepository.findFirstByVesselIdOrderByPredictedAtDesc(vesselId);
        if (cached.isPresent()
                && cached.get().getPredictedAt() != null
                && cached.get().getPredictedAt().isAfter(LocalDateTime.now().minusMinutes(CACHE_MINUTES))) {
            return buildResponseDto(cached.get(), null, null, null);
        }
        return generateAndSavePrediction(vesselId);
    }

    /**
     * Computes a fresh ML watering prediction from live vessel/zone telemetry, persists it, and returns the DTO.
     */
    public PredictionResponseDto generateAndSavePrediction(UUID vesselId) {
        Vessel vessel = vesselRepository.findById(vesselId)
                .orElseThrow(() -> new ResourceNotFound("Vessel not found: " + vesselId));

        Plant plant = vessel.getPlantId() != null
                ? plantRepository.findById(vessel.getPlantId()).orElse(null)
                : null;

        LocalDateTime cutoff = LocalDateTime.now().minusDays(7);
        List<VesselData> rawVesselData = vesselDataRepository
                .findByVesselIdAndValTimestampAfterOrderByValTimestampAsc(vesselId, cutoff);
        if (rawVesselData.isEmpty()) {
            rawVesselData = new ArrayList<>(vesselDataRepository.findByVesselId(vesselId));
            rawVesselData.sort(Comparator.comparing(VesselData::getValTimestamp));
        }

        List<ZoneData> rawZoneData = Collections.emptyList();
        if (vessel.getZoneId() != null) {
            rawZoneData = zoneDataRepository
                    .findByZoneIdAndValTimestampAfterOrderByValTimestampAsc(vessel.getZoneId(), cutoff);
            if (rawZoneData.isEmpty()) {
                rawZoneData = new ArrayList<>(zoneDataRepository.findByZoneId(vessel.getZoneId()));
                rawZoneData.sort(Comparator.comparing(ZoneData::getValTimestamp));
            }
        }

        List<VesselData> sampledVesselData = downsample(rawVesselData, MAX_VESSEL_READINGS);
        List<ZoneData> sampledZoneData = downsample(rawZoneData, MAX_ZONE_READINGS);
        LocalDateTime lastWateredAt = findLastWateredAt(vesselId);

        PredictRequest request = buildMlRequest(vesselId, vessel, plant, sampledVesselData, sampledZoneData, lastWateredAt);
        Optional<PredictResponse> mlResponse = mlPredictionClient.predict(request);

        LocalDate predictedDate;
        double confidenceValue;
        Double hoursRemaining;
        String mlStatus;
        String tierUsed;
        String mlEngine;

        if (mlResponse.isPresent()) {
            PredictResponse res = mlResponse.get();
            predictedDate = parseDateOrDefault(res.getPredictedDate(), LocalDate.now().plusDays(3));
            confidenceValue = res.getConfidence() != null ? res.getConfidence() : 0.85;
            hoursRemaining = res.getHoursRemaining();
            mlStatus = res.getStatus();
            tierUsed = res.getTierUsed();
            mlEngine = res.getMlEngine();
        } else {
            FallbackResult fallback = computeAnalyticalFallback(vessel, plant, sampledVesselData, lastWateredAt);
            predictedDate = fallback.predictedDate;
            confidenceValue = fallback.confidence;
            hoursRemaining = fallback.hoursRemaining;
            mlStatus = fallback.status;
            tierUsed = fallback.tierUsed;
            mlEngine = "Java-Analytical-Fallback";
        }

        double clampedConf = Math.max(0.0, Math.min(1.0, confidenceValue));
        WateringPrediction entity = WateringPrediction.builder()
                .vesselId(vesselId)
                .predictionTypeId(WATERING_PREDICTION_TYPE_ID)
                .predictedDate(predictedDate)
                .predictedAt(LocalDateTime.now())
                .confidence(BigDecimal.valueOf(clampedConf).setScale(4, RoundingMode.HALF_UP))
                .build();

        WateringPrediction saved = predictionRepository.save(entity);
        return buildResponseDto(saved, hoursRemaining, mlStatus, tierUsed, mlEngine);
    }

    public List<WateringPrediction> getPredictionHistory(UUID vesselId) {
        return predictionRepository.findByVesselIdOrderByPredictedAtDesc(vesselId);
    }

    public WateringPrediction savePrediction(WateringPrediction prediction) {
        return predictionRepository.save(prediction);
    }

    private LocalDateTime findLastWateredAt(UUID vesselId) {
        if (wateringEventRepository == null) {
            return null;
        }
        List<WateringEvent> waterings = wateringEventRepository
                .findByVesselIdAndWateredAtAfterOrderByWateredAtAsc(vesselId, LocalDateTime.now().minusDays(30));
        return waterings.isEmpty() ? null : waterings.get(waterings.size() - 1).getWateredAt();
    }

    private PredictRequest buildMlRequest(UUID vesselId,
                                          Vessel vessel,
                                          Plant plant,
                                          List<VesselData> vesselData,
                                          List<ZoneData> zoneData,
                                          LocalDateTime lastWateredAt) {
        List<VesselReadingPayload> vPayloads = new ArrayList<>(vesselData.size());
        for (VesselData vd : vesselData) {
            vPayloads.add(VesselReadingPayload.builder()
                    .recordedAt(vd.getValTimestamp().toString())
                    .soilMoisture(vd.getMoisturePercent())
                    .rawMoisture(vd.getRawMoisture())
                    .build());
        }

        List<ZoneReadingPayload> zPayloads = new ArrayList<>(zoneData.size());
        for (ZoneData zd : zoneData) {
            zPayloads.add(ZoneReadingPayload.builder()
                    .airTemp(zd.getAmbientTemperature())
                    .airHumidity(zd.getAmbientHumidity())
                    .lux(zd.getLux())
                    .build());
        }

        PlantInfoPayload plantPayload = PlantInfoPayload.builder()
                .moistureMin(plant != null && plant.getMoistureMin() != null ? plant.getMoistureMin() : 25)
                .moistureMax(plant != null && plant.getMoistureMax() != null ? plant.getMoistureMax() : 80)
                .wateringBenchmarkDays(plant != null && plant.getWateringBenchmarkDays() != null
                        ? plant.getWateringBenchmarkDays() : 7)
                .build();

        VesselInfoPayload vesselPayload = VesselInfoPayload.builder()
                .vesselSize(vessel.getVesselSize() != null ? vessel.getVesselSize() : 8)
                .soilType(vessel.getSoilType() != null ? vessel.getSoilType() : "Standard Potting Mix")
                .build();

        return PredictRequest.builder()
                .vesselId(vesselId.toString())
                .vesselReadings(vPayloads)
                .plantInfo(plantPayload)
                .vesselInfo(vesselPayload)
                .zoneReadings(zPayloads)
                .lastWateredAt(lastWateredAt != null ? lastWateredAt.toString() : null)
                .build();
    }

    /** Downsamples long telemetry streams while preserving the earliest, latest, and evenly spaced readings. */
    static <T> List<T> downsample(List<T> items, int maxSize) {
        if (items == null || items.size() <= maxSize) {
            return items == null ? Collections.emptyList() : items;
        }
        List<T> sampled = new ArrayList<>(maxSize);
        int lastIdx = items.size() - 1;
        double step = (double) lastIdx / (maxSize - 1);
        for (int i = 0; i < maxSize - 1; i++) {
            sampled.add(items.get((int) Math.round(i * step)));
        }
        sampled.add(items.get(lastIdx));
        return sampled;
    }

    private FallbackResult computeAnalyticalFallback(Vessel vessel,
                                                     Plant plant,
                                                     List<VesselData> readings,
                                                     LocalDateTime lastWateredAt) {
        int moistureMin = (plant != null && plant.getMoistureMin() != null) ? plant.getMoistureMin() : 25;
        int benchmarkDays = (plant != null && plant.getWateringBenchmarkDays() != null)
                ? plant.getWateringBenchmarkDays() : 7;
        int potSize = (vessel.getVesselSize() != null && vessel.getVesselSize() > 0) ? vessel.getVesselSize() : 8;

        boolean manualWateringNewer = lastWateredAt != null && (readings.isEmpty()
                || lastWateredAt.isAfter(readings.get(readings.size() - 1).getValTimestamp()));
        if (manualWateringNewer) {
            double potFactor = Math.pow(Math.max(3.0, potSize) / 8.0, 0.35);
            double cycleHours = Math.max(24.0, benchmarkDays * potFactor * 24.0);
            double elapsedHours = Math.max(0.0, Duration.between(lastWateredAt, LocalDateTime.now()).toMinutes() / 60.0);
            double hoursRemaining = Math.max(0.0, Math.round((cycleHours - elapsedHours) * 10.0) / 10.0);
            LocalDate date = LocalDateTime.now().plusMinutes(Math.round(hoursRemaining * 60.0)).toLocalDate();
            String status = hoursRemaining <= 0.0 ? "NEEDS_WATER_NOW" : (hoursRemaining <= 24.0 ? "WATER_SOON" : "OPTIMAL");
            return new FallbackResult(date, 0.72, hoursRemaining, status, "TIER_1_COLD_START");
        }

        if (!readings.isEmpty() && readings.get(readings.size() - 1).getMoisturePercent() <= moistureMin) {
            String tier = readings.size() >= 3 ? "TIER_2_REGRESSION" : "TIER_1_COLD_START";
            return new FallbackResult(LocalDate.now(), 0.95, 0.0, "NEEDS_WATER_NOW", tier);
        }

        if (readings.size() >= 3) {
            // Isolate latest drying segment since most recent >= 12% watering jump
            int startIdx = 0;
            for (int i = 1; i < readings.size(); i++) {
                if (readings.get(i).getMoisturePercent() - readings.get(i - 1).getMoisturePercent() >= 12) {
                    startIdx = i;
                }
            }
            List<VesselData> cycle = readings.subList(startIdx, readings.size());
            if (cycle.size() >= 3) {
                LocalDateTime t0 = cycle.get(0).getValTimestamp();
                LocalDateTime tLast = cycle.get(cycle.size() - 1).getValTimestamp();
                long spanSeconds = Duration.between(t0, tLast).getSeconds();

                if (spanSeconds >= 10800) {
                    int latestMoisture = cycle.get(cycle.size() - 1).getMoisturePercent();
                    double slope = computeOlsSlopePerHour(cycle, t0);
                    if (slope < -0.01) {
                        double hoursRemaining = (latestMoisture - moistureMin) / Math.abs(slope);
                        LocalDate date = LocalDateTime.now().plusHours(Math.round(hoursRemaining)).toLocalDate();
                        String status = hoursRemaining <= 24 ? "WATER_SOON" : "OPTIMAL";
                        return new FallbackResult(date, 0.85, Math.round(hoursRemaining * 10.0) / 10.0,
                                status, "TIER_2_REGRESSION");
                    }
                }
            }
        }

        double potFactor = Math.pow(Math.max(3.0, potSize) / 8.0, 0.35);
        double days = Math.max(1.0, benchmarkDays * potFactor);
        double hours = Math.round(days * 24.0 * 10.0) / 10.0;
        LocalDate date = LocalDate.now().plusDays(Math.round(days));
        return new FallbackResult(date, 0.65, hours, "OPTIMAL", "TIER_1_COLD_START");
    }

    private double computeOlsSlopePerHour(List<VesselData> cycle, LocalDateTime t0) {
        int n = cycle.size();
        double sumX = 0, sumY = 0;
        double[] x = new double[n];
        double[] y = new double[n];
        for (int i = 0; i < n; i++) {
            x[i] = Duration.between(t0, cycle.get(i).getValTimestamp()).toSeconds() / 3600.0;
            y[i] = cycle.get(i).getMoisturePercent();
            sumX += x[i];
            sumY += y[i];
        }
        double meanX = sumX / n;
        double meanY = sumY / n;
        double num = 0, denom = 0;
        for (int i = 0; i < n; i++) {
            double dx = x[i] - meanX;
            num += dx * (y[i] - meanY);
            denom += dx * dx;
        }
        return denom == 0 ? 0.0 : num / denom;
    }

    private LocalDate parseDateOrDefault(String rawDate, LocalDate fallback) {
        try {
            return LocalDate.parse(rawDate);
        } catch (Exception e) {
            return fallback;
        }
    }

    private PredictionResponseDto buildResponseDto(WateringPrediction prediction,
                                                   Double hoursRemaining,
                                                   String tierUsed,
                                                   String mlEngine) {
        return buildResponseDto(prediction, hoursRemaining, null, tierUsed, mlEngine);
    }

    private PredictionResponseDto buildResponseDto(WateringPrediction prediction,
                                                   Double hoursRemaining,
                                                   String overrideStatus,
                                                   String tierUsed,
                                                   String mlEngine) {
        Long daysRemaining = null;
        String status = "UNKNOWN";

        if (prediction.getPredictedDate() != null) {
            daysRemaining = ChronoUnit.DAYS.between(LocalDate.now(), prediction.getPredictedDate());
            if (daysRemaining <= 0) {
                status = "NEEDS_WATER_NOW";
            } else if (daysRemaining == 1) {
                status = "WATER_SOON";
            } else {
                status = "OPTIMAL";
            }
        }
        if (overrideStatus != null && !overrideStatus.isBlank()) {
            status = overrideStatus;
        }

        return PredictionResponseDto.builder()
                .id(prediction.getId())
                .vesselId(prediction.getVesselId())
                .predictionTypeId(prediction.getPredictionTypeId())
                .predictedDate(prediction.getPredictedDate())
                .daysRemaining(daysRemaining)
                .predictedAt(prediction.getPredictedAt())
                .confidence(prediction.getConfidence())
                .status(status)
                .hoursRemaining(hoursRemaining)
                .tierUsed(tierUsed)
                .mlEngine(mlEngine)
                .build();
    }

    private record FallbackResult(LocalDate predictedDate, double confidence, double hoursRemaining,
                                  String status, String tierUsed) {
    }
}
