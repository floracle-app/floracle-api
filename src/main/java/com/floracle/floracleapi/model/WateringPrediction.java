package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "watering_prediction")
public class WateringPrediction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "vessel_id", nullable = false)
    private UUID vesselId;

    @Column(name = "prediction_type_id")
    private UUID predictionTypeId;

    @Column(name = "predicted_date")
    private LocalDate predictedDate;

    @Builder.Default
    @Column(name = "predicted_at")
    private LocalDateTime predictedAt = LocalDateTime.now();

    @Column(precision = 5, scale = 4)
    private BigDecimal confidence;
}
