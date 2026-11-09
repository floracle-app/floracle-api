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
@IdClass(ZoneDataId.class)
public class ZoneData {

    @Id
    @Column(nullable = false)
    private UUID zoneId;
    @Id
    @Column(nullable = false)
    private LocalDateTime valTimestamp;
    private double ambientTemperature;
    private double ambientHumidity;
    private double lux;
}


