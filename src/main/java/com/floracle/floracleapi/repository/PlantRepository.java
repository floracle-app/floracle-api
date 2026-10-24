package com.floracle.floracleapi.repository;

import com.floracle.floracleapi.model.Plant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;
import java.util.Optional;

@Repository
public interface PlantRepository extends JpaRepository<Plant, UUID> {
    Optional<Plant> findBySpeciesIgnoreCase(String species);
    List<Plant> findTop20ByCommonNameContainingIgnoreCaseOrSpeciesContainingIgnoreCase(String commonName, String species);
}
