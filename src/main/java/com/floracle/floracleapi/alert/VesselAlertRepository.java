package com.floracle.floracleapi.alert;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface VesselAlertRepository extends JpaRepository<VesselAlert, UUID> {

    List<VesselAlert> findByVesselIdAndResolvedAtIsNull(UUID vesselId);

    List<VesselAlert> findAllByOrderByCreatedAtDesc();

    List<VesselAlert> findByResolvedAtIsNullOrderByCreatedAtDesc();

    List<VesselAlert> findByResolvedAtIsNotNullOrderByCreatedAtDesc();

    List<VesselAlert> findByVesselIdOrderByCreatedAtDesc(UUID vesselId);

    List<VesselAlert> findByVesselIdAndResolvedAtIsNullOrderByCreatedAtDesc(UUID vesselId);

    List<VesselAlert> findByVesselIdAndResolvedAtIsNotNullOrderByCreatedAtDesc(UUID vesselId);
}
