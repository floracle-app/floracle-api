package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.ZoneSensor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ZoneSensorRepository extends JpaRepository<ZoneSensor, String> {

}
