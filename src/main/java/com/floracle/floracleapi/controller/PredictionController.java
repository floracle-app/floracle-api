package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.dto.PredictionResponseDto;
import com.floracle.floracleapi.model.WateringPrediction;
import com.floracle.floracleapi.service.PredictionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/predictions")
public class PredictionController {

    private final PredictionService predictionService;

    @Autowired
    public PredictionController(PredictionService predictionService) {
        this.predictionService = predictionService;
    }

    @GetMapping("/vessel/{vesselId}")
    public ResponseEntity<PredictionResponseDto> getLatestPrediction(@PathVariable UUID vesselId) {
        PredictionResponseDto dto = predictionService.getLatestWateringPrediction(vesselId);
        return ResponseEntity.ok(dto);
    }

    @PostMapping("/vessel/{vesselId}/generate")
    public ResponseEntity<PredictionResponseDto> generatePrediction(@PathVariable UUID vesselId) {
        PredictionResponseDto dto = predictionService.generateAndSavePrediction(vesselId);
        return ResponseEntity.ok(dto);
    }

    @GetMapping("/vessel/{vesselId}/history")
    public ResponseEntity<List<WateringPrediction>> getPredictionHistory(@PathVariable UUID vesselId) {
        List<WateringPrediction> history = predictionService.getPredictionHistory(vesselId);
        return ResponseEntity.ok(history);
    }

    @PostMapping
    public ResponseEntity<WateringPrediction> createPrediction(@RequestBody WateringPrediction prediction) {
        WateringPrediction saved = predictionService.savePrediction(prediction);
        return ResponseEntity.ok(saved);
    }
}
