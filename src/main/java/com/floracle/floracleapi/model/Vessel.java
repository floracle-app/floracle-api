package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "vessel")
public class Vessel {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(name = "plant_id")
    private UUID plantId;
    @OneToOne(mappedBy = "vessel", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private VesselSensor sensor;
    @Column(nullable = false)
    private UUID zoneId;
    private String vesselLabel;
    private String soilType;
    private Integer vesselSize;
    private String photoUrl;
    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
