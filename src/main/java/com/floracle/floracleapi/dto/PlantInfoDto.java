package com.floracle.floracleapi.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlantInfoDto {
    private String pid;
    private String commonName;
    private String species;
    private String category;
    private String defaultPhotoUrl;
    private Integer lightMin;     // lux
    private Integer lightMax;
    private Integer moistureMin;  // soil moisture %
    private Integer moistureMax;
    private Integer humidityMin;  // air humidity %
    private Integer humidityMax;
    private Integer tempMin;      // degrees C
    private Integer tempMax;
}