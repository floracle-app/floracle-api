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
@Table(name = "plant")
public class Plant {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID vesselId;
    private String nickname;
    private String commonName;
    private String species;
    private String careLevel;
    private String maintenance;
    private Integer wateringBenchmarkDays;
    private Boolean poisonousToHumans;
    private Boolean poisonousToPets;
    private String description;
    private Integer lightMin;
    private Integer lightMax;
    private Integer moistureMin;
    private Integer moistureMax;
    private Integer humidityMin;
    private Integer humidityMax;
    private Integer tempMin;
    private Integer tempMax;
    private String defaultPhotoUrl;
    @Column(name = "added_at", insertable = false, updatable = false)
    private LocalDateTime addedAt;
}
