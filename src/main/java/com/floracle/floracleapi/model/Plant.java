package com.floracle.floracleapi.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;


@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "plant")
public class Plant {
    @Id
    private String plantId;
    private String commonName;
    private int soilHumidityMax;
    private int soilHumidityMin;
}
