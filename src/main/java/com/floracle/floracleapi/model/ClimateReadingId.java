package com.floracle.floracleapi.model;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

public class ClimateReadingId implements Serializable {
    private UUID id;
    private LocalDateTime recordedAt;

    public ClimateReadingId() {}

    public ClimateReadingId(UUID id, LocalDateTime recordedAt) {
        this.id = id;
        this.recordedAt = recordedAt;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public LocalDateTime getRecordedAt() { return recordedAt; }
    public void setRecordedAt(LocalDateTime recordedAt) { this.recordedAt = recordedAt; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ClimateReadingId that = (ClimateReadingId) o;
        return Objects.equals(id, that.id) && Objects.equals(recordedAt, that.recordedAt);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, recordedAt);
    }
}
