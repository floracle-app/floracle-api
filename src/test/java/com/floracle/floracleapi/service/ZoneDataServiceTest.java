package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.ZoneDataDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.model.ZoneDataId;
import com.floracle.floracleapi.model.ZoneSensor;
import com.floracle.floracleapi.repository.ZoneDataRepository;
import com.floracle.floracleapi.repository.ZoneSensorRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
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
    void createZoneData_stampsTheReadingWithThePairedZoneAndATimestamp() {
        UUID zoneId = UUID.randomUUID();
        when(sensors.findById("AA:BB:CC:00:7F:20")).thenReturn(Optional.of(
                ZoneSensor.builder().id("AA:BB:CC:00:7F:20")
                        .zone(Zone.builder().id(zoneId).build()).build()));
        when(data.save(any(ZoneData.class))).thenAnswer(i -> i.getArgument(0));
        LocalDateTime before = LocalDateTime.now();

        ZoneData saved = service.createZoneData(reading("AA:BB:CC:00:7F:20"));

        assertEquals(zoneId, saved.getZoneId());
        assertEquals(24.5, saved.getAmbientTemperature());
        assertEquals(51, saved.getAmbientHumidity());
        assertEquals(8300, saved.getLux());
        assertNotNull(saved.getValTimestamp());
        assertFalse(saved.getValTimestamp().isBefore(before));
    }

    @Test
    void createZoneData_rejectsAnUnknownSensor() {
        when(sensors.findById("AA:BB:CC:00:7F:20")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFound.class, () -> service.createZoneData(reading("AA:BB:CC:00:7F:20")));
        verify(data, never()).save(any());
    }

    @Test
    void createZoneData_rejectsASensorThatIsNotPairedToAZone() {
        when(sensors.findById("AA:BB:CC:00:7F:20")).thenReturn(Optional.of(
                ZoneSensor.builder().id("AA:BB:CC:00:7F:20").build()));

        assertThrows(ResourceNotFound.class, () -> service.createZoneData(reading("AA:BB:CC:00:7F:20")));
        verify(data, never()).save(any());
    }

    @Test
    void getZoneData_looksUpByTheCompositeKey() {
        ZoneDataId id = new ZoneDataId(UUID.randomUUID(), LocalDateTime.now());
        ZoneData row = ZoneData.builder().zoneId(id.getZoneId()).valTimestamp(id.getValTimestamp()).build();
        when(data.findById(id)).thenReturn(Optional.of(row));

        assertSame(row, service.getZoneData(id).orElseThrow());
    }

    @Test
    void getAll_returnsTheReadingsForTheZone() {
        UUID zoneId = UUID.randomUUID();
        List<ZoneData> readings = List.of(ZoneData.builder().zoneId(zoneId).build());
        when(data.findByZoneId(zoneId)).thenReturn(readings);

        assertSame(readings, service.getAll(zoneId));
    }
}
