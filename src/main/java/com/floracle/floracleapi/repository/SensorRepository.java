package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.Sensor;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SensorRepository extends JpaRepository<Sensor, Long> {
}