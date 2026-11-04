package com.floracle.floracleapi.alert;

import com.floracle.floracleapi.model.Plant;
import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.VesselData;
import com.floracle.floracleapi.model.VesselSensor;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.repository.PlantRepository;
import com.floracle.floracleapi.repository.UserRepository;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.VesselSensorRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class VesselAlertInputsImpTest {

    private final VesselSensorRepository sensors = mock(VesselSensorRepository.class);
    private final VesselRepository vessels = mock(VesselRepository.class);
    private final PlantRepository plants = mock(PlantRepository.class);
    private final RecentReadingRepository readings = mock(RecentReadingRepository.class);
    private final ZoneRepository zones = mock(ZoneRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final RecentZoneReadingRepository zoneReadings = mock(RecentZoneReadingRepository.class);

    private final VesselAlertInputsImpl inputs =
            new VesselAlertInputsImpl(sensors, vessels, plants, readings, zones, users, zoneReadings);

    private final UUID vesselId = UUID.randomUUID();
    private final UUID plantId = UUID.randomUUID();
    private final UUID zoneId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @Test
    void activeVesselIds_onlyIncludesVesselsWithAPairedSensor() {
        Vessel paired = Vessel.builder().id(vesselId).zone(Zone.builder().id(zoneId).build()).build();
        VesselSensor withVessel = VesselSensor.builder().id("AA:BB").vessel(paired).build();
        VesselSensor unpaired = VesselSensor.builder().id("CC:DD").build();
        when(sensors.findAll()).thenReturn(List.of(withVessel, unpaired));

        assertEquals(List.of(vesselId), inputs.activeVesselIds());
    }

    @Test
    void rangesFor_readsTheVesselsPlant() {
        Plant plant = Plant.builder()
                .id(plantId)
                .moistureMin(30).moistureMax(60)
                .lightMin(1000).lightMax(5000)
                .tempMin(15).tempMax(28)
                .humidityMin(40).humidityMax(70)
                .build();
        when(vessels.findById(vesselId)).thenReturn(Optional.of(
                Vessel.builder().id(vesselId).plant(plant)
                        .zone(Zone.builder().id(zoneId).build()).build()));

        PlantRanges r = inputs.rangesFor(vesselId).orElseThrow();

        assertEquals(30.0, r.moistureMin());
        assertEquals(60.0, r.moistureMax());
        assertEquals(1000.0, r.lightMin());
        assertEquals(5000.0, r.lightMax());
        assertEquals(15.0, r.tempMin());
        assertEquals(28.0, r.tempMax());
        assertEquals(40.0, r.humidityMin());
        assertEquals(70.0, r.humidityMax());
    }

    @Test
    void rangesFor_isEmptyWhenTheVesselHasNoPlant() {
        when(vessels.findById(vesselId)).thenReturn(Optional.of(
                Vessel.builder().id(vesselId).zone(Zone.builder().id(zoneId).build()).build()));

        assertTrue(inputs.rangesFor(vesselId).isEmpty());
    }

    @Test
    void latestReadings_mapsMoistureAndTemperature_andLeavesLuxAndHumidityEmpty() {
        VesselData row = VesselData.builder()
                .vesselId(vesselId)
                .valTimestamp(LocalDateTime.of(2026, 10, 29, 10, 0))
                .soilTemperature(22.5)
                .rawMoisture(3000)
                .moisturePercent(5)
                .build();
        when(readings.findByVesselIdOrderByValTimestampDesc(eq(vesselId), any(Pageable.class)))
                .thenReturn(List.of(row));

        List<ReadingSnapshot> result = inputs.latestReadings(vesselId, 4);

        assertEquals(1, result.size());
        ReadingSnapshot s = result.get(0);
        assertEquals(5.0, s.moisturePercent());
        assertEquals(22.5, s.tempC());
        assertNull(s.lux());
        assertNull(s.humidityPercent());
    }

    @Test
    void notificationsEnabled_isFalseWhenTheOwnerTurnedThemOff() {
        givenOwner(User.builder().id(userId).notificationsEnabled(false).build());

        assertFalse(inputs.notificationsEnabled(vesselId));
    }

    @Test
    void notificationsEnabled_isTrueWhenTheOwnerLeftThemOn() {
        givenOwner(User.builder().id(userId).notificationsEnabled(true).build());

        assertTrue(inputs.notificationsEnabled(vesselId));
    }

    @Test
    void notificationsEnabled_defaultsToOnWhenTheOwnerCannotBeFound() {
        when(vessels.findById(vesselId)).thenReturn(Optional.empty());

        assertTrue(inputs.notificationsEnabled(vesselId));
    }

    private void givenOwner(User user) {
        Zone zone = Zone.builder().id(zoneId).user(user).name("Kitchen").build();
        when(vessels.findById(vesselId)).thenReturn(Optional.of(
                Vessel.builder().id(vesselId).zone(zone).build()));
    }
}