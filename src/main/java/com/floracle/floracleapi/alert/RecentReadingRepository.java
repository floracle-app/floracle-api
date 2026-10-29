package com.floracle.floracleapi.alert;

import com.floracle.floracleapi.model.VesselData;
import com.floracle.floracleapi.model.VesselDataId;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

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
}