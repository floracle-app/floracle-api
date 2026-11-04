package com.floracle.floracleapi.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VesselHistoryReadingDto {
    private LocalDateTime timestamp;
    private Integer moisturePercent;
    private Integer rawMoisture;
    private Double soilTemperature;
    private Double ambientTemperature;
    private Double ambientHumidity;
    private Double lux;
}

