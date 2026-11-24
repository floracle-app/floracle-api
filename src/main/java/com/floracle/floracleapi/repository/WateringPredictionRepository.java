package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.WateringPrediction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface WateringPredictionRepository extends JpaRepository<WateringPrediction, UUID> {
    List<WateringPrediction> findByVesselIdOrderByPredictedAtDesc(UUID vesselId);
    Optional<WateringPrediction> findFirstByVesselIdOrderByPredictedAtDesc(UUID vesselId);
    void deleteByVesselId(UUID vesselId);
}
