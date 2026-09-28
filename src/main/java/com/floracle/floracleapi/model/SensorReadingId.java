package com.floracle.floracleapi.model;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Objects;

public class SensorReadingId implements Serializable {

    private Long id;
    private LocalDateTime timestamp;

    public SensorReadingId() {}

    public SensorReadingId(Long id, LocalDateTime timestamp) {
        this.id = id;
        this.timestamp = timestamp;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SensorReadingId)) return false;
        SensorReadingId that = (SensorReadingId) o;
        return Objects.equals(id, that.id) && Objects.equals(timestamp, that.timestamp);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, timestamp);
    }
}