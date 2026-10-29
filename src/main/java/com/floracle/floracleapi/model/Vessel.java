package com.floracle.floracleapi.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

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
    @ToString.Exclude // Prevents Lombok infinite loop in toString()
    @EqualsAndHashCode.Exclude // Prevents Lombok infinite loop in equals/hashCode
    @JsonIgnoreProperties("vessel")
    private VesselSensor sensor;
    @Column(nullable = false)
    private UUID zoneId;
    private String vesselLabel;
    private String soilType;
    private Integer vesselSize;
    private String photoUrl;
    @Builder.Default
    @CreationTimestamp
    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
