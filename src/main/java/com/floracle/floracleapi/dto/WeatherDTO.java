package com.floracle.floracleapi.dto;

import lombok.Builder;
import lombok.Data;
import java.time.Instant;

@Data
@Builder
public class WeatherDTO {
    private Double temperatureC;
    private Double feelsLikeC;
    private Integer humidity;
    private Integer weatherCode;
    private boolean daytime;
    private Double highC;
    private Double lowC;
    private Integer precipProbability;
    private Double uvIndexMax;
    private Instant fetchedAt;
}