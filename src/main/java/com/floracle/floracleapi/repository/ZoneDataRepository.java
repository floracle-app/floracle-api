package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.ZoneData;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ZoneDataRepository extends JpaRepository<ZoneData, UUID> {
    List<ZoneData> findByZoneId(UUID id);
    List<ZoneData> findBySensorId(String  id);

    /** Gives readings that arrived before the sensor was paired to a zone their zone. Returns the row count. */
    @Modifying
    @Query("update ZoneData z set z.zoneId = :zoneId where z.sensorId = :sensorId and z.zoneId is null")
    int assignZoneToUnassigned(@Param("sensorId") String sensorId, @Param("zoneId") UUID zoneId);

}
