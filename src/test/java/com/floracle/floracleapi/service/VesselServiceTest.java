package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.CreateVesselDto;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.VesselSensor;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.VesselSensorRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class VesselServiceTest {

    private final VesselRepository vessels = mock(VesselRepository.class);
    private final VesselSensorRepository sensors = mock(VesselSensorRepository.class);
    private final VesselService service = new VesselService(vessels, sensors);
    private final UUID zoneId = UUID.randomUUID();
    private final UUID plantId = UUID.randomUUID();

    private CreateVesselDto dto(String sensorId, String plantId) {
        return CreateVesselDto.builder().zoneId(zoneId.toString()).vesselLabel("Birdie")
                .vesselSize(8).sensorId(sensorId).plantId(plantId).build();
    }

    private void saveReturnsArgument() {
        when(vessels.save(any(Vessel.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void createVessel_savesThePlantSoAlertsCanFindItsRanges() {
        saveReturnsArgument();

        Vessel saved = service.createVessel(dto(null, plantId.toString()));

        assertEquals(plantId, saved.getPlantId());
        assertEquals(zoneId, saved.getZoneId());
        assertEquals("Birdie", saved.getVesselLabel());
        assertEquals(8, saved.getVesselSize());
    }

    @Test
    void createVessel_pairsANewSensorToTheVessel() {
        saveReturnsArgument();
        when(sensors.findById("AA:BB:CC:00:13:AC")).thenReturn(Optional.empty());

        Vessel saved = service.createVessel(dto("AA:BB:CC:00:13:AC", plantId.toString()));

        assertEquals("AA:BB:CC:00:13:AC", saved.getSensor().getId());
        assertSame(saved, saved.getSensor().getVessel());
    }

    @Test
    void createVessel_reusesASensorThatAlreadyExists() {
        saveReturnsArgument();
        VesselSensor existing = VesselSensor.builder().id("AA:BB:CC:00:13:AC").model("nano").build();
        when(sensors.findById("AA:BB:CC:00:13:AC")).thenReturn(Optional.of(existing));

        Vessel saved = service.createVessel(dto("AA:BB:CC:00:13:AC", null));

        assertSame(existing, saved.getSensor());
        assertSame(saved, existing.getVessel());
    }

    @Test
    void createVessel_worksWithoutASensor() {
        saveReturnsArgument();

        Vessel saved = service.createVessel(dto(null, null));

        assertNull(saved.getSensor());
        assertNull(saved.getPlantId());
        verify(sensors, never()).findById(any());
    }

    @Test
    void createVessel_treatsABlankSensorIdAsNone() {
        saveReturnsArgument();

        assertNull(service.createVessel(dto("  ", "")).getSensor());
        verify(sensors, never()).findById(any());
    }
}
