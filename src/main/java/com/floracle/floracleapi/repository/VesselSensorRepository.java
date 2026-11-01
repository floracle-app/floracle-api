package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.VesselSensor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface VesselSensorRepository extends JpaRepository<VesselSensor, String> {

}
