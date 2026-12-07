package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.WateringEventDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.WateringEvent;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.WateringEventRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WateringEventServiceTest {

    private final WateringEventRepository events = mock(WateringEventRepository.class);
    private final VesselRepository vessels = mock(VesselRepository.class);
    private final WateringEventService service = new WateringEventService(events, vessels);

    @Test
    void logSavesAWateringForAnExistingVessel() {
        UUID id = UUID.randomUUID();
        when(vessels.findById(id)).thenReturn(Optional.of(mock(Vessel.class)));
        when(events.save(any(WateringEvent.class))).thenAnswer(i -> i.getArgument(0));

        WateringEventDto dto = service.log(id);

        ArgumentCaptor<WateringEvent> saved = ArgumentCaptor.forClass(WateringEvent.class);
        verify(events).save(saved.capture());
        assertEquals(id, saved.getValue().getVesselId());
        assertNotNull(dto.wateredAt());
    }

    @Test
    void logRejectsAnUnknownVessel() {
        UUID id = UUID.randomUUID();
        when(vessels.findById(id)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFound.class, () -> service.log(id));
        verify(events, never()).save(any());
    }

    @Test
    void listLooksBackAtLeastOneDay() {
        UUID id = UUID.randomUUID();
        when(vessels.findById(id)).thenReturn(Optional.of(mock(Vessel.class)));
        when(events.findByVesselIdAndWateredAtAfterOrderByWateredAtAsc(eq(id), any())).thenReturn(List.of());

        service.list(id, 0);

        ArgumentCaptor<LocalDateTime> since = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(events).findByVesselIdAndWateredAtAfterOrderByWateredAtAsc(eq(id), since.capture());
        assertTrue(since.getValue().isBefore(LocalDateTime.now().minusHours(23)));
    }

    @Test
    void logRefreshesWateringPredictionWhenPredictionServiceProvided() {
        UUID id = UUID.randomUUID();
        PredictionService predictionService = mock(PredictionService.class);
        WateringEventService integratedService = new WateringEventService(events, vessels, predictionService);

        when(vessels.findById(id)).thenReturn(Optional.of(mock(Vessel.class)));
        when(events.save(any(WateringEvent.class))).thenAnswer(i -> i.getArgument(0));

        integratedService.log(id);

        verify(predictionService).generateAndSavePrediction(id);
    }
}
