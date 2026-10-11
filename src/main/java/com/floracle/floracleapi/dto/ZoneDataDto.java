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
    private long zoneId;
    private long sensorId;
    private int rawValue;
    private int convertedValue;
}
