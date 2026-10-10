package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.Plant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;


public interface PlantRepository extends JpaRepository<Plant, String> {
}
