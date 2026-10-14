package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.VesselData;
import com.floracle.floracleapi.model.ZoneData;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface VesselDataRepository extends JpaRepository<VesselData, UUID> {
    List<VesselData> findByVesselId(UUID id);
    List<VesselData> findBySensorId(String  id);
}
