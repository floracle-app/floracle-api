package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonIgnore;

@Entity
@Table(name = "vessel_readings")
@IdClass(VesselReadingId.class)
public class VesselReading {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Id
    @Column(name = "recorded_at")
    private LocalDateTime recordedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vessel_id", nullable = false)
    @JsonIgnore
    private Vessel vessel;

    @Column(name = "soil_moisture")
    private Integer soilMoisture;

    @Column(name = "soil_temp")
    private java.math.BigDecimal soilTemp;

    @Column(name = "reading_type")
    private String readingType;

    public VesselReading() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public Vessel getVessel() { return vessel; }
    public void setVessel(Vessel vessel) { this.vessel = vessel; }

    public Integer getSoilMoisture() { return soilMoisture; }
    public void setSoilMoisture(Integer soilMoisture) { this.soilMoisture = soilMoisture; }

    public java.math.BigDecimal getSoilTemp() { return soilTemp; }
    public void setSoilTemp(java.math.BigDecimal soilTemp) { this.soilTemp = soilTemp; }

    public String getReadingType() { return readingType; }
    public void setReadingType(String readingType) { this.readingType = readingType; }

    public LocalDateTime getRecordedAt() { return recordedAt; }
    public void setRecordedAt(LocalDateTime recordedAt) { this.recordedAt = recordedAt; }
}
