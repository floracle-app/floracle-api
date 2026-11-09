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
    private final Zone zone = Zone.builder().id(zoneId).build();

    private void zoneExists() {
        when(zones.findById(zoneId)).thenReturn(Optional.of(zone));
        when(sensors.save(any(ZoneSensor.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void pairSensor_createsTheSensorAndLinksItToTheZone() {
        zoneExists();
        when(sensors.findById("AA:BB:CC:00:7F:20")).thenReturn(Optional.empty());

        ZoneSensor saved = service.pairSensor(zoneId, "AA:BB:CC:00:7F:20");

        assertEquals("AA:BB:CC:00:7F:20", saved.getId());
        assertSame(zone, saved.getZone());
        assertNotNull(saved.getPairedAt());
    }

    @Test
    void pairSensor_movesAnExistingSensorToThisZone() {
        zoneExists();
        ZoneSensor existing = ZoneSensor.builder().id("AA:BB:CC:00:7F:20")
                .zone(Zone.builder().id(UUID.randomUUID()).build()).model("nano").build();
        when(sensors.findById("AA:BB:CC:00:7F:20")).thenReturn(Optional.of(existing));

        ZoneSensor saved = service.pairSensor(zoneId, "AA:BB:CC:00:7F:20");

        assertSame(existing, saved);
        assertSame(zone, saved.getZone());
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
