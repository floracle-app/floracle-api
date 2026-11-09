package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.ZoneDataDto;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.model.ZoneSensor;
import com.floracle.floracleapi.repository.ZoneDataRepository;
import com.floracle.floracleapi.repository.ZoneSensorRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ZoneDataServiceTest {

    private final ZoneDataRepository data = mock(ZoneDataRepository.class);
    private final ZoneSensorRepository sensors = mock(ZoneSensorRepository.class);
    private final ZoneDataService service = new ZoneDataService(data, sensors);

    private static ZoneDataDto reading(String sensorId) {
        return ZoneDataDto.builder().sensorId(sensorId)
                .ambientTemperature(24.5).ambientHumidity(51).lux(8300).build();
    }

    @Test
    void createZoneData_stampsTheReadingWithThePairedZone() {
        UUID zoneId = UUID.randomUUID();
        when(sensors.findById("AA:BB:CC:00:7F:20")).thenReturn(Optional.of(
                ZoneSensor.builder().id("AA:BB:CC:00:7F:20").zoneId(zoneId).build()));
        when(data.save(any(ZoneData.class))).thenAnswer(i -> i.getArgument(0));

        ZoneData saved = service.createZoneData(reading("AA:BB:CC:00:7F:20"));

        assertEquals(zoneId, saved.getZoneId());
        assertEquals("AA:BB:CC:00:7F:20", saved.getSensorId());
        assertEquals(24.5, saved.getAmbientTemperature());
    }

    @Test
    void createZoneData_stillStoresReadingsFromAnUnpairedSensor() {
        when(sensors.findById("AA:BB:CC:00:7F:20")).thenReturn(Optional.empty());
        when(data.save(any(ZoneData.class))).thenAnswer(i -> i.getArgument(0));

        ZoneData saved = service.createZoneData(reading("AA:BB:CC:00:7F:20"));

        assertNull(saved.getZoneId());
        assertEquals("AA:BB:CC:00:7F:20", saved.getSensorId());
    }

    @Test
    void createZoneData_handlesASensorThatExistsButHasNoZone() {
        when(sensors.findById("AA:BB:CC:00:7F:20")).thenReturn(Optional.of(
                ZoneSensor.builder().id("AA:BB:CC:00:7F:20").build()));
        when(data.save(any(ZoneData.class))).thenAnswer(i -> i.getArgument(0));

        assertNull(service.createZoneData(reading("AA:BB:CC:00:7F:20")).getZoneId());
    }
}
