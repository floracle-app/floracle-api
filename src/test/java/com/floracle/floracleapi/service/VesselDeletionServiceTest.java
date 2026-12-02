package com.floracle.floracleapi.service;

import com.floracle.floracleapi.alert.RecentReadingRepository;
import com.floracle.floracleapi.alert.VesselAlertRepository;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.VesselSensor;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.WateringPredictionRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class VesselDeletionServiceTest {

    private VesselRepository vessels;
    private ZoneRepository zones;
    private VesselAlertRepository alerts;
    private RecentReadingRepository readings;
    private WateringPredictionRepository predictions;
    private VesselDeletionService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID otherUserId = UUID.randomUUID();
    private final UUID vesselId = UUID.randomUUID();
    private final UUID zoneId = UUID.randomUUID();
    private final String sensorMac = "70:4B:CA:4D:9A:60";

    @BeforeEach
    void setUp() {
        vessels = mock(VesselRepository.class);
        zones = mock(ZoneRepository.class);
        alerts = mock(VesselAlertRepository.class);
        readings = mock(RecentReadingRepository.class);
        predictions = mock(WateringPredictionRepository.class);

        service = new VesselDeletionService(vessels, zones, alerts, readings, predictions);
    }

    @Test
    void delete_success_cleansUpAlertsReadingsPredictionsAndVessel() {
        Zone zone = Zone.builder().id(zoneId).userId(userId).build();
        VesselSensor sensor = VesselSensor.builder().id(sensorMac).build();
        Vessel vessel = Vessel.builder().id(vesselId).zoneId(zoneId).sensor(sensor).build();

        when(vessels.findById(vesselId)).thenReturn(Optional.of(vessel));
        when(zones.findById(zoneId)).thenReturn(Optional.of(zone));

        service.delete(userId, vesselId);

        verify(alerts).deleteByVesselId(vesselId);
        verify(readings).deleteAllForVessel(vesselId, sensorMac);
        verify(predictions).deleteByVesselId(vesselId);
        verify(vessels).delete(vessel);
    }

    @Test
    void delete_success_whenSensorNull() {
        Zone zone = Zone.builder().id(zoneId).userId(userId).build();
        Vessel vessel = Vessel.builder().id(vesselId).zoneId(zoneId).sensor(null).build();

        when(vessels.findById(vesselId)).thenReturn(Optional.of(vessel));
        when(zones.findById(zoneId)).thenReturn(Optional.of(zone));

        service.delete(userId, vesselId);

        verify(alerts).deleteByVesselId(vesselId);
        verify(readings).deleteAllForVessel(vesselId, null);
        verify(predictions).deleteByVesselId(vesselId);
        verify(vessels).delete(vessel);
    }

    @Test
    void delete_throwsResourceNotFound_whenVesselDoesNotExist() {
        when(vessels.findById(vesselId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFound.class, () -> service.delete(userId, vesselId));

        verifyNoInteractions(alerts);
        verifyNoInteractions(readings);
        verifyNoInteractions(predictions);
        verify(vessels, never()).delete(any());
    }

    @Test
    void delete_throwsResourceNotFound_whenUserDoesNotOwnZone() {
        Zone zone = Zone.builder().id(zoneId).userId(otherUserId).build();
        Vessel vessel = Vessel.builder().id(vesselId).zoneId(zoneId).build();

        when(vessels.findById(vesselId)).thenReturn(Optional.of(vessel));
        when(zones.findById(zoneId)).thenReturn(Optional.of(zone));

        assertThrows(ResourceNotFound.class, () -> service.delete(userId, vesselId));

        verifyNoInteractions(alerts);
        verifyNoInteractions(readings);
        verifyNoInteractions(predictions);
        verify(vessels, never()).delete(any());
    }

    @Test
    void delete_throwsResourceNotFound_whenVesselHasNoZone() {
        Vessel vessel = Vessel.builder().id(vesselId).zoneId(null).build();

        when(vessels.findById(vesselId)).thenReturn(Optional.of(vessel));

        assertThrows(ResourceNotFound.class, () -> service.delete(userId, vesselId));

        verifyNoInteractions(alerts);
        verifyNoInteractions(readings);
        verifyNoInteractions(predictions);
        verify(vessels, never()).delete(any());
    }
}
