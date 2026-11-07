package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.model.ZoneSensor;
import com.floracle.floracleapi.repository.ZoneRepository;
import com.floracle.floracleapi.service.ZoneDataService;
import com.floracle.floracleapi.service.ZoneService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ZoneControllerTest {

    private final ZoneRepository zones = mock(ZoneRepository.class);
    private final ZoneService zoneService = mock(ZoneService.class);
    private final ZoneController controller =
            new ZoneController(mock(ZoneDataService.class), zones, zoneService);
    private final UUID userId = UUID.randomUUID();
    private final UUID zoneId = UUID.randomUUID();

    private void saveAssignsId() {
        when(zones.save(any(Zone.class))).thenAnswer(i -> {
            Zone z = i.getArgument(0);
            z.setId(zoneId);
            return z;
        });
    }

    @Test
    void createZone_pairsTheSensorWhenOneIsGiven() {
        saveAssignsId();

        ResponseEntity<Zone> res = controller.createZone(
                new ZoneController.CreateZoneRequest(userId, "Kitchen", "AA:BB:CC:00:7F:20"));

        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertEquals(zoneId, res.getBody().getId());
        verify(zoneService).pairSensor(zoneId, "AA:BB:CC:00:7F:20");
    }

    @Test
    void createZone_worksWithoutASensor() {
        saveAssignsId();

        ResponseEntity<Zone> res = controller.createZone(
                new ZoneController.CreateZoneRequest(userId, "Kitchen", null));

        assertEquals(HttpStatus.OK, res.getStatusCode());
        verify(zoneService, never()).pairSensor(any(), any());
    }

    @Test
    void createZone_ignoresABlankSensorId() {
        saveAssignsId();

        controller.createZone(new ZoneController.CreateZoneRequest(userId, "Kitchen", " "));

        verify(zoneService, never()).pairSensor(any(), any());
    }

    @Test
    void pairSensor_returnsTheLinkedSensor() {
        ZoneSensor sensor = ZoneSensor.builder().id("AA:BB:CC:00:7F:20").zoneId(zoneId).build();
        when(zoneService.pairSensor(zoneId, "AA:BB:CC:00:7F:20")).thenReturn(sensor);

        ResponseEntity<ZoneSensor> res = controller.pairSensor(zoneId,
                new ZoneController.PairSensorRequest("AA:BB:CC:00:7F:20"));

        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertSame(sensor, res.getBody());
    }

    @Test
    void pairSensor_is404ForAnUnknownZone() {
        when(zoneService.pairSensor(eq(zoneId), any())).thenThrow(new ResourceNotFound("no zone"));

        ResponseEntity<ZoneSensor> res = controller.pairSensor(zoneId,
                new ZoneController.PairSensorRequest("AA:BB:CC:00:7F:20"));

        assertEquals(HttpStatus.NOT_FOUND, res.getStatusCode());
    }

    @Test
    void pairSensor_is400WhenTheSensorIdIsMissing() {
        assertEquals(HttpStatus.BAD_REQUEST,
                controller.pairSensor(zoneId, new ZoneController.PairSensorRequest(null)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                controller.pairSensor(zoneId, new ZoneController.PairSensorRequest(" ")).getStatusCode());
    }
}
