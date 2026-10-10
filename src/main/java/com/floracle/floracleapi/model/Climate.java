package com.floracle.floracleapi.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;


@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "climate")
public class Climate {

    @Id
    @Column(length = 30)
    private String regionId; // e.g., "GRID_40.6_-73.7"
    @Column(nullable = false)
    private Double latitude;
    @Column(nullable = false)
    private Double longitude;
    @Column(name = "winter_solar_avg")
    private Double winterSolarAvg;
    @Column(name = "summer_solar_avg")
    private Double summerSolarAvg;
    @Column(name = "min_temp_c")
    private Double minTempC; // Lowest regional winter baseline
    @Column(name = "max_temp_c")
    private Double maxTempC; // Highest regional summer baseline
    @Column(name = "last_updated")
    private LocalDateTime lastUpdated;

    @PrePersist
    @PreUpdate
    public void onSave() {
        this.lastUpdated = LocalDateTime.now();
    }
}

