package com.floracle.floracleapi.alert;

import com.floracle.floracleapi.model.VesselData;
import com.floracle.floracleapi.model.VesselDataId;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Alert-only view of the vessel_data table. Kept in the alert package so Katie's
 * VesselDataRepository stays untouched.
 */
@Repository
public interface RecentReadingRepository extends JpaRepository<VesselData, VesselDataId> {

    /** Newest first. Pass PageRequest.of(0, n) to get only the latest n readings. */
    List<VesselData> findByVesselIdOrderByValTimestampDesc(UUID vesselId, Pageable pageable);

    /** Highest valid soil temperature since the given time, or null if there are no readings. */
    @Query("select max(d.soilTemperature) from VesselData d "
            + "where d.vesselId = :vesselId and d.valTimestamp >= :since "
            + "and d.soilTemperature between :lo and :hi")
    Double maxSoilTemperatureSince(@Param("vesselId") UUID vesselId,
                                   @Param("since") LocalDateTime since,
                                   @Param("lo") double lo,
                                   @Param("hi") double hi);

    /** Vessels that have sent at least one reading since the given time. */
    @Query("select distinct d.vesselId from VesselData d "
            + "where d.vesselId is not null and d.valTimestamp >= :since")
    List<UUID> vesselIdsWithReadingsSince(@Param("since") LocalDateTime since);

    /** Removes a vessel's readings, plus unattached readings from its sensor. */
    @Modifying
    @Query(value = "delete from vessel_data where vessel_id = :vesselId "
            + "or (vessel_id is null and sensor_id = cast(:sensorId as text))",
            nativeQuery = true)
    int deleteAllForVessel(@Param("vesselId") UUID vesselId, @Param("sensorId") String sensorId);
}