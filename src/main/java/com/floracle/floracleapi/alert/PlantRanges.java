package com.floracle.floracleapi.alert;

public record PlantRanges(
        Double moistureMin, Double moistureMax,
        Double lightMin, Double lightMax,
        Double tempMin, Double tempMax,
        Double humidityMin, Double humidityMax) {
}

