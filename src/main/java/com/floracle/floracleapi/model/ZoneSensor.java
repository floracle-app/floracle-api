package com.floracle.floracleapi.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.*;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "zone_sensor")
public class ZoneSensor {

    @Id
    private String id;
    @OneToOne( fetch = FetchType.LAZY)
    @JoinColumn(name = "zone_id")
    @ToString.Exclude // Prevents Lombok infinite loop in toString()
    @EqualsAndHashCode.Exclude // Prevents Lombok infinite loop in equals/hashCode
    @JsonIgnoreProperties("sensor")
    private Zone zone;
    private String model;
    @Builder.Default
    private LocalDateTime pairedAt = LocalDateTime.now();
}
