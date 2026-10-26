package com.floracle.floracleapi.alert;

import java.util.List;
import java.util.Optional;
import java.util.UUID;


public interface VesselAlertInputs {

    List<UUID> activeVesselIds();

    Optional<PlantRanges> rangesFor(UUID vesselId);

    /** Newest first, at most {@code count} readings. */
    List<ReadingSnapshot> latestReadings(UUID vesselId, int count);

    boolean notificationsEnabled(UUID vesselId);
}
