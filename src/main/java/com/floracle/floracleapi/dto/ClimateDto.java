package com.floracle.floracleapi.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClimateDto {
    private Double winterSolarAvgMmol;
    private Double summerSolarAvgMmol;
    private Double minTempCelsius; // Lowest regional winter baseline
    private Double maxTempCelsius; // Highest regional summer baseline
}

