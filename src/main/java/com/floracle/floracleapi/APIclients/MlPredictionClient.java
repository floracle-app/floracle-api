package com.floracle.floracleapi.APIclients;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * HTTP client bridging Spring Boot backend telemetry to the Python Scikit-Learn ML microservice.
 */
@Component
@Slf4j
public class MlPredictionClient {

    private final RestClient restClient;

    public MlPredictionClient(@Value("${ml.service.url:http://localhost:8082}") String mlServiceUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(1500));
        factory.setReadTimeout(Duration.ofMillis(3000));
        this.restClient = RestClient.builder()
                .baseUrl(mlServiceUrl)
                // Buffer request bytes so Content-Length is always set (avoids chunked encoding against BaseHTTPRequestHandler)
                .requestFactory(new BufferingClientHttpRequestFactory(factory))
                .build();
    }

    /**
     * Calls POST /predict on the Python ML microservice.
     * Returns empty if the microservice is offline so the caller can fall back gracefully.
     */
    public Optional<PredictResponse> predict(PredictRequest request) {
        try {
            PredictResponse response = restClient.post()
                    .uri("/predict")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(PredictResponse.class);
            if (response == null || response.getPredictedDate() == null) {
                return Optional.empty();
            }
            return Optional.of(response);
        } catch (Exception e) {
            log.warn("ML prediction microservice unavailable ({}), using analytical fallback", e.getMessage());
            return Optional.empty();
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PredictRequest {
        @JsonProperty("vessel_id")
        private String vesselId;

        @JsonProperty("vessel_readings")
        private List<VesselReadingPayload> vesselReadings;

        @JsonProperty("plant_info")
        private PlantInfoPayload plantInfo;

        @JsonProperty("vessel_info")
        private VesselInfoPayload vesselInfo;

        @JsonProperty("zone_readings")
        private List<ZoneReadingPayload> zoneReadings;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VesselReadingPayload {
        @JsonProperty("recorded_at")
        private String recordedAt;

        @JsonProperty("soil_moisture")
        private Integer soilMoisture;

        @JsonProperty("rawMoisture")
        private Integer rawMoisture;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ZoneReadingPayload {
        @JsonProperty("air_temp")
        private Double airTemp;

        @JsonProperty("air_humidity")
        private Double airHumidity;

        private Double lux;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PlantInfoPayload {
        @JsonProperty("moisture_min")
        private Integer moistureMin;

        @JsonProperty("moisture_max")
        private Integer moistureMax;

        @JsonProperty("watering_benchmark_days")
        private Integer wateringBenchmarkDays;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VesselInfoPayload {
        @JsonProperty("vessel_size")
        private Integer vesselSize;

        @JsonProperty("soil_type")
        private String soilType;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class PredictResponse {
        @JsonProperty("vessel_id")
        private String vesselId;

        @JsonProperty("prediction_type_id")
        private String predictionTypeId;

        @JsonProperty("predicted_date")
        private String predictedDate;

        private Double confidence;

        @JsonProperty("hours_remaining")
        private Double hoursRemaining;

        private String status;

        @JsonProperty("tier_used")
        private String tierUsed;

        @JsonProperty("ml_engine")
        private String mlEngine;
    }
}
