package com.floracle.floracleapi.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder


public class ZoneDataDto {
    private String sensorId;
    private double ambientTemperature;
    private int ambientHumidity;
    private int lux;
}
