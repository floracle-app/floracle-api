package com.floracle.floracleapi.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import java.util.List;

@Data
public class OpenMeteoArchiveResponse {
    private DailyData daily;

    @Data
    public static class DailyData {
        private List<String> time;

        @JsonProperty("shortwave_radiation_sum")
        private List<Double> shortwaveRadiationSum;

        @JsonProperty("temperature_2m_min")
        private List<Double> temperature2mMin;

        @JsonProperty("temperature_2m_max")
        private List<Double> temperature2mMax;
    }
}