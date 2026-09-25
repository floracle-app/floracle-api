package com.floracle.floracleapi.dto;

import java.time.LocalDateTime;

public class SensorReadingResponse {
    private Long id;
    private Long sensorId;
    private LocalDateTime timestamp;
    private Double soilHumidityClean;
    private Double soilConductivityClean;
    private Double lightClean;
    private Double envHumidityClean;
    private Double envTempClean;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getSensorId() { return sensorId; }
    public void setSensorId(Long v) { this.sensorId = v; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(LocalDateTime v) { this.timestamp = v; }
    public Double getSoilHumidityClean() { return soilHumidityClean; }
    public void setSoilHumidityClean(Double v) { this.soilHumidityClean = v; }
    public Double getSoilConductivityClean() { return soilConductivityClean; }
    public void setSoilConductivityClean(Double v) { this.soilConductivityClean = v; }
    public Double getLightClean() { return lightClean; }
    public void setLightClean(Double v) { this.lightClean = v; }
    public Double getEnvHumidityClean() { return envHumidityClean; }
    public void setEnvHumidityClean(Double v) { this.envHumidityClean = v; }
    public Double getEnvTempClean() { return envTempClean; }
    public void setEnvTempClean(Double v) { this.envTempClean = v; }
}