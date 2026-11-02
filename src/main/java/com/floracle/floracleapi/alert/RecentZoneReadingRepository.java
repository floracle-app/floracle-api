package com.floracle.floracleapi.alert;

import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.model.ZoneDataId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Read-only lookups of a zone's recent light and humidity readings, used by the alert check. */
public interface RecentZoneReadingRepository extends JpaRepository<ZoneData, ZoneDataId> {

    /** Readings for one zone from {@code from} onward, newest first. */
    List<ZoneData> findByZoneIdAndValTimestampGreaterThanEqualOrderByValTimestampDesc(UUID zoneId, LocalDateTime from);
}