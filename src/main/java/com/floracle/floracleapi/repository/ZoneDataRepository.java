package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.ZoneData;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ZoneDataRepository extends JpaRepository<ZoneData, UUID> {
    List<ZoneData> findByZoneId(UUID id);
    List<ZoneData> findBySensorId(String id);
    Optional<ZoneData> findFirstByZoneIdOrderByValTimestampDesc(UUID zoneId);
}
