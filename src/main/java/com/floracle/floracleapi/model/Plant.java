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
@Table(name = "plants")
public class Plant {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "vessel_id", nullable = false)
    private UUID vesselId;

    private String nickname;

    @Column(name = "common_name")
    private String commonName;

    private String species;

    @Column(name = "care_level")
    private String careLevel;

    private String maintenance;

    @Column(name = "watering_benchmark_days")
    private Integer wateringBenchmarkDays;

    @Column(name = "poisonous_to_humans")
    private Boolean poisonousToHumans;

    @Column(name = "poisonous_to_pets")
    private Boolean poisonousToPets;

    private String description;

    @Column(name = "light_min")
    private Integer lightMin;

    @Column(name = "light_max")
    private Integer lightMax;

    @Column(name = "moisture_min")
    private Integer moistureMin;

    @Column(name = "moisture_max")
    private Integer moistureMax;

    @Column(name = "humidity_min")
    private Integer humidityMin;

    @Column(name = "humidity_max")
    private Integer humidityMax;

    @Column(name = "temp_min")
    private Integer tempMin;

    @Column(name = "temp_max")
    private Integer tempMax;

    @Column(name = "default_photo_url")
    private String defaultPhotoUrl;

    @Column(name = "added_at", insertable = false, updatable = false)
    private LocalDateTime addedAt;
}
