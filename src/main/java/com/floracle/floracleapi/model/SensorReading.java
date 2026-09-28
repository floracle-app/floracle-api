package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "sensor_reading")
@IdClass(SensorReadingId.class)
public class SensorReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Id
    @Column(name = "timestamp", nullable = false)
    private LocalDateTime timestamp;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sensor_id", nullable = false)
    private Sensor sensor;

    @Column(name = "soil_humidity_raw")
    private Integer soilHumidityRaw;

    @Column(name = "soil_humidity_clean")
    private Double soilHumidityClean;

    @Column(name = "soil_conductivity_raw")
    private Integer soilConductivityRaw;

    @Column(name = "soil_conductivity_clean")
    private Double soilConductivityClean;

    @Column(name = "light_raw")
    private Integer lightRaw;

    @Column(name = "light_clean")
    private Double lightClean;

    @Column(name = "env_humidity_raw")
    private Integer envHumidityRaw;

    @Column(name = "env_humidity_clean")
    private Double envHumidityClean;

    @Column(name = "env_temp_raw")
    private Integer envTempRaw;

    @Column(name = "env_temp_clean")
    private Double envTempClean;

    // Getters and setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public LocalDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }

    public Sensor getSensor() { return sensor; }
    public void setSensor(Sensor sensor) { this.sensor = sensor; }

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