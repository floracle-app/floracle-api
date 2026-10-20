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
public class VesselDto {
    private String id;
    private UUID zoneId;
    private UUID plantId;
    private String vesselLabel;
    //private String soilType;
    private Integer vesselSize;
    //private String photoUrl;
}
