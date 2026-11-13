package com.floracle.floracleapi.alert;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VesselAlertInputs {

    List<UUID> activeVesselIds();

    Optional<PlantRanges> rangesFor(UUID vesselId);

    /** Newest first, at most {@code count} readings. */
    List<ReadingSnapshot> latestReadings(UUID vesselId, int count);

    boolean notificationsEnabled(UUID vesselId);

    /** Highest valid temperature since the given time (for the drastic-drop rule). */
    default Optional<Double> maxTemperatureSince(UUID vesselId, Instant since) {
        return Optional.empty();
    }
}