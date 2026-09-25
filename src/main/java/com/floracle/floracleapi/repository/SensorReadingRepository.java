package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.SensorReading;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface SensorReadingRepository extends JpaRepository<SensorReading, Long> {
    Optional<SensorReading> findTopBySensor_IdOrderByTimestampDesc(Long sensorId);
}