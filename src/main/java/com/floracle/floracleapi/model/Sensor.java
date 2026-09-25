package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "sensor")
public class Sensor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Integer calibrationLow;
    private Integer calibrationHigh;
    private LocalDateTime pairedAt;
    private LocalDateTime lastSeenAt;

    public Sensor() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Integer getCalibrationLow() { return calibrationLow; }
    public void setCalibrationLow(Integer calibrationLow) { this.calibrationLow = calibrationLow; }
    public Integer getCalibrationHigh() { return calibrationHigh; }
    public void setCalibrationHigh(Integer calibrationHigh) { this.calibrationHigh = calibrationHigh; }
    public LocalDateTime getPairedAt() { return pairedAt; }
    public void setPairedAt(LocalDateTime pairedAt) { this.pairedAt = pairedAt; }
    public LocalDateTime getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(LocalDateTime lastSeenAt) { this.lastSeenAt = lastSeenAt; }
}