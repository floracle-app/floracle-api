package com.floracle.floracleapi.model;

import com.fasterxml.jackson.annotation.JsonIdentityInfo;
import com.fasterxml.jackson.annotation.ObjectIdGenerators;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@JsonIdentityInfo(
        generator = ObjectIdGenerators.PropertyGenerator.class,
        property = "dataId"
)

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "vessel_data")
public class VesselData {
    //I will fix the ID to be a zone/timestamp id later
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID dataId;
    private UUID vesselId;
    private double soilTemperature;
    private int rawMoisture;
    private int moisturePercent;
    private LocalDateTime valTimestamp;
}

