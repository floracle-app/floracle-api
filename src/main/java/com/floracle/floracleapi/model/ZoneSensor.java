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

//    // Note: Zone model may need to be imported or exist. Assuming it exists since Katie is working on it.
//    @Column(nullable = false)
//    private UUID zoneId;
    private String model;
    private LocalDateTime pairedAt;
}
