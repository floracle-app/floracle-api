package com.floracle.floracleapi.alert;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface VesselAlertRepository extends JpaRepository<VesselAlert, UUID> {

    void deleteByVesselId(UUID vesselId);

    List<VesselAlert> findByVesselIdAndResolvedAtIsNull(UUID vesselId);

    List<VesselAlert> findAllByOrderByCreatedAtDesc();

    List<VesselAlert> findByResolvedAtIsNullOrderByCreatedAtDesc();

    List<VesselAlert> findByResolvedAtIsNotNullOrderByCreatedAtDesc();

    List<VesselAlert> findByVesselIdOrderByCreatedAtDesc(UUID vesselId);

    List<VesselAlert> findByVesselIdAndResolvedAtIsNullOrderByCreatedAtDesc(UUID vesselId);

    List<VesselAlert> findByVesselIdAndResolvedAtIsNotNullOrderByCreatedAtDesc(UUID vesselId);
    /** True when this vessel already had an alert of this type created after {@code after} (excluding the given one). */
    boolean existsByVesselIdAndTypeAndCreatedAtAfterAndIdNot(UUID vesselId, AlertType type, Instant after, UUID id);

}
