package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonIgnore;

@Entity
@Table(name = "vessel_readings")
public class VesselReading {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vessel_id", nullable = false)
    @JsonIgnore
    private Vessel vessel;

    @Column(name = "soil_moisture")
    private Integer soilMoisture;

    @Column(name = "soil_temp")
    private Double soilTemp;

    @Column(name = "reading_type")
    private String readingType;

    @Column(name = "recorded_at")
    private LocalDateTime recordedAt;

    public VesselReading() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public Vessel getVessel() { return vessel; }
    public void setVessel(Vessel vessel) { this.vessel = vessel; }

    public Integer getSoilMoisture() { return soilMoisture; }
    public void setSoilMoisture(Integer soilMoisture) { this.soilMoisture = soilMoisture; }

    public Double getSoilTemp() { return soilTemp; }
    public void setSoilTemp(Double soilTemp) { this.soilTemp = soilTemp; }

    public String getReadingType() { return readingType; }
    public void setReadingType(String readingType) { this.readingType = readingType; }

    public LocalDateTime getRecordedAt() { return recordedAt; }
    public void setRecordedAt(LocalDateTime recordedAt) { this.recordedAt = recordedAt; }
}
