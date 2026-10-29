package com.floracle.floracleapi.alert;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SuggestionRepository extends JpaRepository<Suggestion, UUID> {


    Optional<Suggestion> findFirstByAlertTypeAndActiveTrueOrderByPriorityAsc(AlertType alertType);
}
