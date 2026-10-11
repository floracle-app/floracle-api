package com.floracle.floracleapi.dto;

import jakarta.persistence.Column;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClimateDto {
    private Double winterSolarAvg;
    private Double summerSolarAvg;
    private Double minTemp; // Lowest regional winter baseline
    private Double maxTemp; // Highest regional summer baseline
}
