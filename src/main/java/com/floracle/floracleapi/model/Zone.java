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
@Table(name = "zone")
public class Zone {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;
    @OneToOne(mappedBy = "zone", cascade = CascadeType.ALL, orphanRemoval = true)
    @ToString.Exclude // Prevents Lombok infinite loop in toString()
    @EqualsAndHashCode.Exclude // Prevents Lombok infinite loop in equals/hashCode
    @JsonIgnoreProperties("zone")
    private ZoneSensor sensor;
    @Column(nullable = false)
    private String name;
    @Builder.Default
    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
