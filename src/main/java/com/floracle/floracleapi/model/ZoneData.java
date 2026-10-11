package com.floracle.floracleapi.model;

import com.fasterxml.jackson.annotation.JsonIdentityInfo;
import com.fasterxml.jackson.annotation.ObjectIdGenerators;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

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
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long dataId;
    private long zoneId;
    private int rawValue;
    private int convertedValue;
    private LocalDateTime valTimestamp;
}

