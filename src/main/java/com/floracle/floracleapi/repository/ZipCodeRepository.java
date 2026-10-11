package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.ZipCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ZipCodeRepository extends JpaRepository<ZipCode, String> {
}
