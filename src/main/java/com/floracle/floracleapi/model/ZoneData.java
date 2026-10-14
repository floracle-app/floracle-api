package com.floracle.floracleapi.model;

import com.fasterxml.jackson.annotation.JsonIdentityInfo;
import com.fasterxml.jackson.annotation.ObjectIdGenerators;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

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
@Table(name = "zone_data")
public class ZoneData {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID dataId;
    private UUID zoneId;
    //TODO this should be removed eventually
    private String sensorId;
    private double ambientTemperature;
    private double ambientHumidity;
    private double lux;
    @Builder.Default
    @CreationTimestamp
    private LocalDateTime valTimestamp = LocalDateTime.now();
}

