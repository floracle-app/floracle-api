package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.Vessel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface VesselRepository extends JpaRepository<Vessel, UUID> {
    List<Vessel> findByZoneId(UUID zoneId);

}
