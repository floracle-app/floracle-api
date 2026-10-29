package com.floracle.floracleapi.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateVesselDto {
    private String sensorId;
    private String zoneId;
    private String vesselLabel;
    //private String soilType;
    private Integer vesselSize;
    //private String photoUrl;
}
