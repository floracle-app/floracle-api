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
@Table(name = "vessel_sensor")
public class VesselSensor {

    @Id
    private String id;
    @OneToOne( fetch = FetchType.LAZY)
    @JoinColumn(name = "vessel_id")
    @ToString.Exclude // Prevents Lombok infinite loop in toString()
    @EqualsAndHashCode.Exclude // Prevents Lombok infinite loop in equals/hashCode
    @JsonIgnoreProperties("sensor")
    private Vessel vessel;
    private String model;
    @Column(name = "dry_val")
    private Integer dryVal;
    @Column(name = "wet_val")
    private Integer wetVal;
    @Column(name = "paired_at")
    private LocalDateTime pairedAt;
    @Column(name = "last_calibrated")
    private LocalDateTime lastCalibrated;
}
