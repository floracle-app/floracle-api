package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "zone_readings")
@IdClass(ZoneReadingId.class)
public class ZoneReading {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Id
    @Column(name = "recorded_at")
    private LocalDateTime recordedAt;

    @Column(name = "zone_id", nullable = false)
    private UUID zoneId;

    private Integer light;

    @Column(name = "air_temp")
    private java.math.BigDecimal airTemp;

    @Column(name = "air_humidity")
    private java.math.BigDecimal airHumidity;

    public ZoneReading() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public LocalDateTime getRecordedAt() { return recordedAt; }
    public void setRecordedAt(LocalDateTime recordedAt) { this.recordedAt = recordedAt; }

    public UUID getZoneId() { return zoneId; }
    public void setZoneId(UUID zoneId) { this.zoneId = zoneId; }

    public Integer getLight() { return light; }
    public void setLight(Integer light) { this.light = light; }

    public java.math.BigDecimal getAirTemp() { return airTemp; }
    public void setAirTemp(java.math.BigDecimal airTemp) { this.airTemp = airTemp; }

    public java.math.BigDecimal getAirHumidity() { return airHumidity; }
    public void setAirHumidity(java.math.BigDecimal airHumidity) { this.airHumidity = airHumidity; }
}
