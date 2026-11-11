package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.model.ZoneDataId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ZoneDataRepository extends JpaRepository<ZoneData, ZoneDataId> {
    List<ZoneData> findByZoneId(UUID id);
    List<ZoneData> findByZoneIdAndValTimestampAfterOrderByValTimestampAsc(UUID zoneId, LocalDateTime after);
    Optional<ZoneData> findFirstByZoneIdOrderByValTimestampDesc(UUID zoneId);
}
