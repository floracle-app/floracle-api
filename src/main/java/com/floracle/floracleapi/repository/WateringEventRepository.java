package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.WateringEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface WateringEventRepository extends JpaRepository<WateringEvent, UUID> {
    List<WateringEvent> findByVesselIdAndWateredAtAfterOrderByWateredAtAsc(UUID vesselId, LocalDateTime since);
}
