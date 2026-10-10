package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonIgnore;

@Entity
@Table(name = "zone_sensors")
public class ZoneSensor {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    // Note: Zone model may need to be imported or exist. Assuming it exists since Katie is working on it.
    @Column(name = "zone_id", nullable = false)
    private UUID zoneId;

    private String model;

    @Column(name = "paired_at")
    private LocalDateTime pairedAt;

    public ZoneSensor() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getZoneId() { return zoneId; }
    public void setZoneId(UUID zoneId) { this.zoneId = zoneId; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }

    public LocalDateTime getPairedAt() { return pairedAt; }
    public void setPairedAt(LocalDateTime pairedAt) { this.pairedAt = pairedAt; }
}
