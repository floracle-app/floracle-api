package com.floracle.floracleapi.dto;

import java.time.LocalDateTime;

public class SensorReadingRequest {
    private LocalDateTime timestamp;
    private Integer soilHumidityRaw;
    private Integer soilConductivityRaw;
    private Integer lightRaw;
    private Integer envHumidityRaw;
    private Integer envTempRaw;

    public LocalDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
    public Integer getSoilHumidityRaw() { return soilHumidityRaw; }
    public void setSoilHumidityRaw(Integer v) { this.soilHumidityRaw = v; }
    public Integer getSoilConductivityRaw() { return soilConductivityRaw; }
    public void setSoilConductivityRaw(Integer v) { this.soilConductivityRaw = v; }
    public Integer getLightRaw() { return lightRaw; }
    public void setLightRaw(Integer v) { this.lightRaw = v; }
    public Integer getEnvHumidityRaw() { return envHumidityRaw; }
    public void setEnvHumidityRaw(Integer v) { this.envHumidityRaw = v; }
    public Integer getEnvTempRaw() { return envTempRaw; }
    public void setEnvTempRaw(Integer v) { this.envTempRaw = v; }
}