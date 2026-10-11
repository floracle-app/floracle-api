package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "climate_readings")
@IdClass(ClimateReadingId.class)
public class ClimateReading {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Id
    @Column(name = "recorded_at")
    private LocalDateTime recordedAt;

    @Column(name = "climate_id", nullable = false)
    private UUID climateId;

    @Column(name = "temp")
    private java.math.BigDecimal temp;

    @Column(name = "humidity")
    private java.math.BigDecimal humidity;

    public ClimateReading() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public LocalDateTime getRecordedAt() { return recordedAt; }
    public void setRecordedAt(LocalDateTime recordedAt) { this.recordedAt = recordedAt; }

    public UUID getClimateId() { return climateId; }
    public void setClimateId(UUID climateId) { this.climateId = climateId; }

    public java.math.BigDecimal getTemp() { return temp; }
    public void setTemp(java.math.BigDecimal temp) { this.temp = temp; }

    public java.math.BigDecimal getHumidity() { return humidity; }
    public void setHumidity(java.math.BigDecimal humidity) { this.humidity = humidity; }
}
