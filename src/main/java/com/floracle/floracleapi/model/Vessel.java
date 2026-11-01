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
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plant_id", foreignKey = @ForeignKey(name = "fk_vessel_plant"))
    private Plant plant;
    @OneToOne(mappedBy = "vessel", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @ToString.Exclude // Prevents Lombok infinite loop in toString()
    @EqualsAndHashCode.Exclude // Prevents Lombok infinite loop in equals/hashCode
    @JsonIgnoreProperties("vessel")
    private VesselSensor sensor;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "zone_id", foreignKey = @ForeignKey(name = "fk_vessel_zone"))
    private Zone zone;
    private String vesselLabel;
    private String soilType;
    private Integer vesselSize;
    private String photoUrl;
    @Builder.Default
    @CreationTimestamp
    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
