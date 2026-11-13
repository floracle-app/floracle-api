package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.CreateVesselDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.VesselSensor;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.VesselSensorRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class VesselServiceTest {

    private final VesselRepository vessels = mock(VesselRepository.class);
    private final VesselSensorRepository sensors = mock(VesselSensorRepository.class);
    private final ZoneRepository zones = mock(ZoneRepository.class);
    private final VesselService service = new VesselService(vessels, sensors, zones);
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

    private Zone zoneOf(UUID id, UUID userId) {
        return Zone.builder().id(id).userId(userId).name("Zone").build();
    }

    @Test
    void moveToZone_changesTheVesselsZone() {
        saveReturnsArgument();
        UUID user = UUID.randomUUID();
        UUID target = UUID.randomUUID();
        Vessel vessel = Vessel.builder().id(UUID.randomUUID()).zoneId(zoneId).build();
        when(vessels.findById(vessel.getId())).thenReturn(Optional.of(vessel));
        when(zones.findById(target)).thenReturn(Optional.of(zoneOf(target, user)));
        when(zones.findById(zoneId)).thenReturn(Optional.of(zoneOf(zoneId, user)));

        assertEquals(target, service.moveToZone(vessel.getId(), target).getZoneId());
    }

    @Test
    void moveToZone_refusesAZoneOfAnotherUser() {
        Vessel vessel = Vessel.builder().id(UUID.randomUUID()).zoneId(zoneId).build();
        UUID target = UUID.randomUUID();
        when(vessels.findById(vessel.getId())).thenReturn(Optional.of(vessel));
        when(zones.findById(target)).thenReturn(Optional.of(zoneOf(target, UUID.randomUUID())));
        when(zones.findById(zoneId)).thenReturn(Optional.of(zoneOf(zoneId, UUID.randomUUID())));

        assertThrows(IllegalArgumentException.class, () -> service.moveToZone(vessel.getId(), target));
        verify(vessels, never()).save(any());
    }

    @Test
    void moveToZone_failsForAnUnknownZone() {
        Vessel vessel = Vessel.builder().id(UUID.randomUUID()).zoneId(zoneId).build();
        when(vessels.findById(vessel.getId())).thenReturn(Optional.of(vessel));

        assertThrows(ResourceNotFound.class, () -> service.moveToZone(vessel.getId(), UUID.randomUUID()));
    }
}
