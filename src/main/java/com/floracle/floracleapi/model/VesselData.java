package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "vessel_data")
@IdClass(VesselDataId.class)
public class VesselData {
    @Id
    @Column(nullable = false)
    private UUID vesselId;
    @Id
    @Column(nullable = false)
    private LocalDateTime valTimestamp;
    private double soilTemperature;
    private int rawMoisture;
    private int moisturePercent;
}
