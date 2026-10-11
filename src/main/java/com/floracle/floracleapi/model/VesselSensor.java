package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonIgnore;

@Entity
@Table(name = "vessel_sensors")
public class VesselSensor {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vessel_id", nullable = false)
    @JsonIgnore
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

    public VesselSensor() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public Vessel getVessel() { return vessel; }
    public void setVessel(Vessel vessel) { this.vessel = vessel; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }

    public Integer getDryVal() { return dryVal; }
    public void setDryVal(Integer dryVal) { this.dryVal = dryVal; }

    public Integer getWetVal() { return wetVal; }
    public void setWetVal(Integer wetVal) { this.wetVal = wetVal; }

    public LocalDateTime getPairedAt() { return pairedAt; }
    public void setPairedAt(LocalDateTime pairedAt) { this.pairedAt = pairedAt; }

    public LocalDateTime getLastCalibrated() { return lastCalibrated; }
    public void setLastCalibrated(LocalDateTime lastCalibrated) { this.lastCalibrated = lastCalibrated; }
}
