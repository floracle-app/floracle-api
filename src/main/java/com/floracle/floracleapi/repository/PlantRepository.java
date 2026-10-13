package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.Plant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface PlantRepository extends JpaRepository<Plant, UUID> {
    List<Plant> findByVesselId(UUID vesselId);
}
