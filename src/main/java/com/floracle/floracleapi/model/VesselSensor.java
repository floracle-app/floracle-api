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
@Table(name = "vessel_sensor")
public class VesselSensor {

    @Id
    private String id;
    @OneToOne( fetch = FetchType.LAZY)
    @JoinColumn(name = "vessel_id", nullable = false)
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
