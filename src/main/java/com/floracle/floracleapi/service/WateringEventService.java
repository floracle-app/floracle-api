package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.WateringEventDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.WateringEvent;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.WateringEventRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Slf4j
public class WateringEventService {

    private final WateringEventRepository events;
    private final VesselRepository vessels;
    private final PredictionService predictionService;

    public WateringEventService(WateringEventRepository events, VesselRepository vessels) {
        this(events, vessels, null);
    }

    @Autowired
    public WateringEventService(WateringEventRepository events, VesselRepository vessels,
                                PredictionService predictionService) {
        this.events = events;
        this.vessels = vessels;
        this.predictionService = predictionService;
    }

    /** Records that the plant was watered just now and refreshes its watering forecast. */
    @Transactional
    public WateringEventDto log(UUID vesselId) {
        requireVessel(vesselId);
        WateringEvent saved = events.save(WateringEvent.builder().vesselId(vesselId).build());
        if (predictionService != null) {
            try {
                predictionService.generateAndSavePrediction(vesselId);
            } catch (Exception e) {
                log.warn("Could not refresh watering prediction after watering log for {}: {}", vesselId, e.getMessage());
            }
        }
        return toDto(saved);
    }

    /** Waterings from the last {@code days} days (at least 1), oldest first. */
    @Transactional(readOnly = true)
    public List<WateringEventDto> list(UUID vesselId, int days) {
        requireVessel(vesselId);
        LocalDateTime since = LocalDateTime.now().minusDays(Math.max(1, days));
        return events.findByVesselIdAndWateredAtAfterOrderByWateredAtAsc(vesselId, since)
                .stream()
                .map(WateringEventService::toDto)
                .toList();
    }

    private void requireVessel(UUID vesselId) {
        vessels.findById(vesselId)
                .orElseThrow(() -> new ResourceNotFound("Vessel not found: " + vesselId));
    }

    private static WateringEventDto toDto(WateringEvent e) {
        return new WateringEventDto(e.getId(), e.getWateredAt());
    }
}
