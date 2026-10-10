package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.model.ZoneData;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ZoneDataRepository extends JpaRepository<ZoneData, Long> {
    List<ZoneData> findByZoneId(Long id);
}
