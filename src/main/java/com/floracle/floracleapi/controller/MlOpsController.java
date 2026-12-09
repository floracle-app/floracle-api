package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.APIclients.MlPredictionClient;
import com.floracle.floracleapi.service.MlRetrainingJob;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Operational endpoints for inspecting active ML models, retraining history,
 * Kaggle disease classifiers, and triggering on-demand retraining.
 */
@RestController
@RequestMapping("/api/ml")
public class MlOpsController {

    private final MlPredictionClient mlClient;
    private final MlRetrainingJob retrainingJob;

    public MlOpsController(MlPredictionClient mlClient, MlRetrainingJob retrainingJob) {
        this.mlClient = mlClient;
        this.retrainingJob = retrainingJob;
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getMlStatus() {
        Map<String, Object> response = new LinkedHashMap<>();
        Optional<Map<String, Object>> health = mlClient.getHealth();
        Optional<Map<String, Object>> retrainStatus = mlClient.getRetrainStatus();
        Optional<Map<String, Object>> diseaseMeta = mlClient.getDiseaseMetadata();

        response.put("mlServiceOnline", health.isPresent());
        health.ifPresent(h -> response.put("health", h));
        retrainStatus.ifPresent(r -> {
            response.put("wateringModel", r.get("current_model"));
            response.put("monthlyRetrainDue", r.get("monthly_retrain_due"));
            response.put("retrainingHistory", r.get("retraining_history"));
        });
        diseaseMeta.ifPresent(d -> response.put("diseaseModels", d));

        return ResponseEntity.ok(response);
    }

    @PostMapping("/retrain")
    public ResponseEntity<Map<String, Object>> retrainNow(
            @RequestParam(defaultValue = "true") boolean force,
            @RequestParam(required = false) Integer lookbackDays) {
        Optional<Map<String, Object>> res = retrainingJob.triggerRetrain(force, lookbackDays, "manual_api");
        if (res.isEmpty()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("status", "UNAVAILABLE", "error", "ML microservice is offline"));
        }
        return ResponseEntity.ok(res.get());
    }
}
