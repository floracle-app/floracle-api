package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.Climate;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClimateRepository extends JpaRepository<Climate, String> {
}
