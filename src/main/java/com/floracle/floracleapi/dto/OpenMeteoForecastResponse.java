package com.floracle.floracleapi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class OpenMeteoForecastResponse {
    private Current current;
    private Daily daily;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Current {
        @JsonProperty("temperature_2m")       private Double temperature2m;
        @JsonProperty("apparent_temperature") private Double apparentTemperature;
        @JsonProperty("relative_humidity_2m") private Integer relativeHumidity2m;
        @JsonProperty("weather_code")         private Integer weatherCode;
        @JsonProperty("is_day")               private Integer isDay;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Daily {
        @JsonProperty("temperature_2m_max")           private List<Double> temperature2mMax;
        @JsonProperty("temperature_2m_min")           private List<Double> temperature2mMin;
        @JsonProperty("precipitation_probability_max") private List<Integer> precipitationProbabilityMax;
        @JsonProperty("uv_index_max")                 private List<Double> uvIndexMax;
    }
}