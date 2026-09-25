package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "sensor_reading")
public class SensorReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "sensor_id", nullable = false)
    private Sensor sensor;

    private LocalDateTime timestamp;

    private Integer soilHumidityRaw;
    private Double soilHumidityClean;
    private Integer soilConductivityRaw;
    private Double soilConductivityClean;
    private Integer lightRaw;
    private Double lightClean;
    private Integer envHumidityRaw;
    private Double envHumidityClean;
    private Integer envTempRaw;
    private Double envTempClean;

    public SensorReading() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Sensor getSensor() { return sensor; }
    public void setSensor(Sensor sensor) { this.sensor = sensor; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
    public Integer getSoilHumidityRaw() { return soilHumidityRaw; }
    public void setSoilHumidityRaw(Integer v) { this.soilHumidityRaw = v; }
    public Double getSoilHumidityClean() { return soilHumidityClean; }
    public void setSoilHumidityClean(Double v) { this.soilHumidityClean = v; }
    public Integer getSoilConductivityRaw() { return soilConductivityRaw; }
    public void setSoilConductivityRaw(Integer v) { this.soilConductivityRaw = v; }
    public Double getSoilConductivityClean() { return soilConductivityClean; }
    public void setSoilConductivityClean(Double v) { this.soilConductivityClean = v; }
    public Integer getLightRaw() { return lightRaw; }
    public void setLightRaw(Integer v) { this.lightRaw = v; }
    public Double getLightClean() { return lightClean; }
    public void setLightClean(Double v) { this.lightClean = v; }
    public Integer getEnvHumidityRaw() { return envHumidityRaw; }
    public void setEnvHumidityRaw(Integer v) { this.envHumidityRaw = v; }
    public Double getEnvHumidityClean() { return envHumidityClean; }
    public void setEnvHumidityClean(Double v) { this.envHumidityClean = v; }
    public Integer getEnvTempRaw() { return envTempRaw; }
    public void setEnvTempRaw(Integer v) { this.envTempRaw = v; }
    public Double getEnvTempClean() { return envTempClean; }
    public void setEnvTempClean(Double v) { this.envTempClean = v; }
}