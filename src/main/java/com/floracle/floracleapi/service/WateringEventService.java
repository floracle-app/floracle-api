package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.WateringEventDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.WateringEvent;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.WateringEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class WateringEventService {

    private final WateringEventRepository events;
    private final VesselRepository vessels;

    public WateringEventService(WateringEventRepository events, VesselRepository vessels) {
        this.events = events;
        this.vessels = vessels;
    }

    /** Records that the plant was watered just now. */
    @Transactional
    public WateringEventDto log(UUID vesselId) {
        requireVessel(vesselId);
        WateringEvent saved = events.save(WateringEvent.builder().vesselId(vesselId).build());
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
