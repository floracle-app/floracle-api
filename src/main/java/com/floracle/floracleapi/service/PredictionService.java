package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.PredictionResponseDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.WateringPrediction;
import com.floracle.floracleapi.repository.WateringPredictionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class PredictionService {

    private final WateringPredictionRepository predictionRepository;

    @Autowired
    public PredictionService(WateringPredictionRepository predictionRepository) {
        this.predictionRepository = predictionRepository;
    }

    public PredictionResponseDto getLatestWateringPrediction(UUID vesselId) {
        WateringPrediction prediction = predictionRepository.findFirstByVesselIdOrderByPredictedAtDesc(vesselId)
                .orElseThrow(() -> new ResourceNotFound("No prediction found for vessel id: " + vesselId));

        Long daysRemaining = null;
        String status = "UNKNOWN";

        if (prediction.getPredictedDate() != null) {
            daysRemaining = ChronoUnit.DAYS.between(LocalDate.now(), prediction.getPredictedDate());
            if (daysRemaining <= 0) {
                status = "NEEDS_WATER_NOW";
            } else if (daysRemaining == 1) {
                status = "WATER_SOON";
            } else {
                status = "OPTIMAL";
            }
        }

        return PredictionResponseDto.builder()
                .id(prediction.getId())
                .vesselId(prediction.getVesselId())
                .predictionTypeId(prediction.getPredictionTypeId())
                .predictedDate(prediction.getPredictedDate())
                .daysRemaining(daysRemaining)
                .predictedAt(prediction.getPredictedAt())
                .confidence(prediction.getConfidence())
                .status(status)
                .build();
    }

    public List<WateringPrediction> getPredictionHistory(UUID vesselId) {
        return predictionRepository.findByVesselIdOrderByPredictedAtDesc(vesselId);
    }

    public WateringPrediction savePrediction(WateringPrediction prediction) {
        return predictionRepository.save(prediction);
    }
}
