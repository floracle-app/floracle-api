package com.floracle.floracleapi.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VesselDto {
    private String id;
    private String zoneId;
    private String vesselLabel;
    private String soilType;
    private Integer vesselSize;
    private String photoUrl;
}
