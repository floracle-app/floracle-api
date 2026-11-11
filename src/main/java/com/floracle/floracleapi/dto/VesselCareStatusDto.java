package com.floracle.floracleapi.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VesselCareStatusDto {
    private UUID vesselId;
    private String vesselLabel;
    private UUID plantId;
    private String plantName;
    private String species;
    private LocalDateTime lastReadingAt;

    private MetricStatus moisture;
    private MetricStatus temperature;
    private MetricStatus light;
    private MetricStatus humidity;

    private String overallStatus; // OPTIMAL, ATTENTION_NEEDED, UNKNOWN
    private PredictionSummaryDto wateringPrediction;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class MetricStatus {
        private Number current;
        private Number min;
        private Number max;
        private String status;  // TOO_LOW, IDEAL, TOO_HIGH, UNKNOWN
        private String label;   // e.g. "Thirsty", "Well watered", "Overwatered", "Optimal"
        private String unit;    // "%", "°C", "lux"
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PredictionSummaryDto {
        private String predictedDate;
        private Long daysRemaining;
        private Double confidence;
        private String status;
    }
}

