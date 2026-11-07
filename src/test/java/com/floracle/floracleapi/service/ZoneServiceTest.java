package com.floracle.floracleapi.service;

import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.model.ZoneSensor;
import com.floracle.floracleapi.repository.ZoneDataRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import com.floracle.floracleapi.repository.ZoneSensorRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ZoneServiceTest {

    private final ZoneRepository zones = mock(ZoneRepository.class);
    private final ZoneSensorRepository sensors = mock(ZoneSensorRepository.class);
    private final ZoneDataRepository data = mock(ZoneDataRepository.class);
    private final ZoneService service = new ZoneService(zones, sensors, data);
    private final UUID zoneId = UUID.randomUUID();

    private void zoneExists() {
        when(zones.findById(zoneId)).thenReturn(Optional.of(Zone.builder().id(zoneId).build()));
        when(sensors.save(any(ZoneSensor.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void pairSensor_createsTheSensorAndLinksItToTheZone() {
        zoneExists();
        when(sensors.findById("AA:BB:CC:00:7F:20")).thenReturn(Optional.empty());

        ZoneSensor saved = service.pairSensor(zoneId, "AA:BB:CC:00:7F:20");

        assertEquals("AA:BB:CC:00:7F:20", saved.getId());
        assertEquals(zoneId, saved.getZoneId());
        assertNotNull(saved.getPairedAt());
    }

    @Test
    void pairSensor_movesAnExistingSensorToThisZone() {
        zoneExists();
        ZoneSensor existing = ZoneSensor.builder().id("AA:BB:CC:00:7F:20")
                .zoneId(UUID.randomUUID()).model("nano").build();
        when(sensors.findById("AA:BB:CC:00:7F:20")).thenReturn(Optional.of(existing));

        ZoneSensor saved = service.pairSensor(zoneId, "AA:BB:CC:00:7F:20");

        assertSame(existing, saved);
        assertEquals(zoneId, saved.getZoneId());
    }

    @Test
    void pairSensor_givesEarlierReadingsTheZone() {
        zoneExists();
        when(sensors.findById("AA:BB:CC:00:7F:20")).thenReturn(Optional.empty());

        service.pairSensor(zoneId, "AA:BB:CC:00:7F:20");

        verify(data).assignZoneToUnassigned("AA:BB:CC:00:7F:20", zoneId);
    }

    @Test
    void pairSensor_trimsTheSensorId() {
        zoneExists();
        when(sensors.findById("AA:BB:CC:00:7F:20")).thenReturn(Optional.empty());

        assertEquals("AA:BB:CC:00:7F:20", service.pairSensor(zoneId, "  AA:BB:CC:00:7F:20 ").getId());
    }

    @Test
    void pairSensor_rejectsAnUnknownZone() {
        when(zones.findById(zoneId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFound.class, () -> service.pairSensor(zoneId, "AA:BB:CC:00:7F:20"));
        verify(sensors, never()).save(any());
    }

    @Test
    void pairSensor_rejectsABlankSensorId() {
        assertThrows(IllegalArgumentException.class, () -> service.pairSensor(zoneId, " "));
        assertThrows(IllegalArgumentException.class, () -> service.pairSensor(zoneId, null));
    }
}
