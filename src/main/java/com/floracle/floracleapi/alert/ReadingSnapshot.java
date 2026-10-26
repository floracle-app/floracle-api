package com.floracle.floracleapi.alert;

import java.time.Instant;


public record ReadingSnapshot(
        Instant recordedAt,
        Double moisturePercent,
        Double lux,
        Double tempC,
        Double humidityPercent) {
}
