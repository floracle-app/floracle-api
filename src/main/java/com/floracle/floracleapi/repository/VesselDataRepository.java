package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.VesselData;
import com.floracle.floracleapi.model.VesselDataId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface VesselDataRepository extends JpaRepository<VesselData, VesselDataId> {
    List<VesselData> findByVesselId(UUID id);
    List<VesselData> findByVesselIdAndValTimestampAfterOrderByValTimestampAsc(UUID vesselId, LocalDateTime after);
    Optional<VesselData> findFirstByVesselIdOrderByValTimestampDesc(UUID vesselId);
}
