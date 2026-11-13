package com.floracle.floracleapi.alert;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AlertServiceCooldownTest {

    private final VesselAlertRepository alerts = mock(VesselAlertRepository.class);
    private final AlertService service = new AlertService(
            alerts, mock(SuggestionRepository.class), mock(UserVesselLookup.class), mock(AlertDtoMapper.class));

    private static AlertDto dto(UUID vessel, AlertType type) {
        return new AlertDto(UUID.randomUUID(), vessel, null, null, type, Severity.HIGH,
                "msg", null, null, null, Instant.now(), null);
    }

    @Test
    void aRepeatOfTheSameTypeWithinTwelveHoursIsNotPushed() {
        Instant now = Instant.parse("2026-11-13T12:00:00Z");
        UUID vessel = UUID.randomUUID();
        AlertDto repeat = dto(vessel, AlertType.LOW_MOISTURE);
        AlertDto fresh = dto(vessel, AlertType.HIGH_TEMPERATURE);
        when(alerts.existsByVesselIdAndTypeAndCreatedAtAfterAndIdNot(
                eq(vessel), eq(AlertType.LOW_MOISTURE), eq(now.minus(AlertService.NOTIFY_COOLDOWN)), eq(repeat.id())))
                .thenReturn(true);

        assertEquals(List.of(fresh), service.notifiable(List.of(repeat, fresh), now));
    }

    @Test
    void aFirstAlertIsAlwaysPushed() {
        UUID vessel = UUID.randomUUID();
        AlertDto first = dto(vessel, AlertType.LOW_MOISTURE);
        assertEquals(List.of(first), service.notifiable(List.of(first), Instant.now()));
    }
}