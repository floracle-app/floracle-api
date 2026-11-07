package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "zone_sensor")
public class ZoneSensor {

    @Id
    private String id;

    /** The zone this sensor measures. Null until the sensor is paired to a zone. */
    @Column(name = "zone_id")
    private UUID zoneId;
    private String model;
    private LocalDateTime pairedAt;
}
