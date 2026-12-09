package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/** One time a person watered a plant. The moisture graph uses these instead of guessing. */
@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "watering_event")
public class WateringEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "vessel_id", nullable = false)
    private UUID vesselId;

    @Builder.Default
    @Column(name = "watered_at", nullable = false)
    private LocalDateTime wateredAt = LocalDateTime.now();
}
