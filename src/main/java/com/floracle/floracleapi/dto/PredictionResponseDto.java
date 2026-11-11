package com.floracle.floracleapi.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PredictionResponseDto {
    private UUID id;
    private UUID vesselId;
    private UUID predictionTypeId;
    private LocalDate predictedDate;
    private Long daysRemaining;
    private LocalDateTime predictedAt;
    private BigDecimal confidence;
    private String status;
    private Double hoursRemaining;
    private String tierUsed;
    private String mlEngine;
}
