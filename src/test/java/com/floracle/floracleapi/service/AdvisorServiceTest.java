package com.floracle.floracleapi.service;

import com.floracle.floracleapi.APIclients.MlPredictionClient;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Plant;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.VesselData;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.repository.PlantRepository;
import com.floracle.floracleapi.repository.VesselDataRepository;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.ZoneDataRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdvisorServiceTest {

    private VesselRepository vessels;
    private PlantRepository plants;
    private VesselDataRepository vesselData;
    private ZoneDataRepository zoneData;
    private MlPredictionClient mlClient;
    private AdvisorService service;

    @BeforeEach
    void setUp() {
        vessels = mock(VesselRepository.class);
        plants = mock(PlantRepository.class);
        vesselData = mock(VesselDataRepository.class);
        zoneData = mock(ZoneDataRepository.class);
        mlClient = mock(MlPredictionClient.class);
        service = new AdvisorService(vessels, plants, vesselData, zoneData, mlClient);
    }

    @Test
    void diagnoseVessel_sanitizesMinus127ProbeAndForwardsTelemetry() {
        UUID vesselId = UUID.randomUUID();
        UUID zoneId = UUID.randomUUID();
        UUID plantId = UUID.randomUUID();

        Vessel vessel = Vessel.builder().id(vesselId).zoneId(zoneId).plantId(plantId).vesselLabel("Birdie").build();
        Plant plant = Plant.builder().id(plantId).commonName("Spider plant").moistureMin(20).moistureMax(65).build();
        VesselData vd = VesselData.builder()
                .vesselId(vesselId)
                .valTimestamp(LocalDateTime.now().minusMinutes(5))
                .soilTemperature(-127.0)
                .moisturePercent(84)
                .build();
        ZoneData zd = ZoneData.builder()
                .zoneId(zoneId)
                .valTimestamp(LocalDateTime.now().minusMinutes(5))
                .ambientTemperature(22.5)
                .ambientHumidity(76.0)
                .lux(1200.0)
                .build();

        when(vessels.findById(vesselId)).thenReturn(Optional.of(vessel));
        when(plants.findById(plantId)).thenReturn(Optional.of(plant));
        when(vesselData.findByVesselIdAndValTimestampAfterOrderByValTimestampAsc(eq(vesselId), any()))
                .thenReturn(List.of(vd));
        when(zoneData.findByZoneIdAndValTimestampAfterOrderByValTimestampAsc(eq(zoneId), any()))
                .thenReturn(List.of(zd));
        when(mlClient.diagnosePlant(any())).thenReturn(Optional.of(Map.of(
                "plant_name", "Spider plant",
                "diagnosis", "Root Rot Risk detected",
                "urgency", "HIGH"
        )));

        Map<String, Object> result = service.diagnoseVessel(vesselId, "Leaves drooping", null);
        assertEquals("Root Rot Risk detected", result.get("diagnosis"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(mlClient).diagnosePlant(captor.capture());

        @SuppressWarnings("unchecked")
        Map<String, Object> summary = (Map<String, Object>) captor.getValue().get("sensor_summary");
        assertEquals(84.0, (Double) summary.get("moisture"));
        assertTrue(((Double) summary.get("soil_temp")) > 10.0, "Disconnected -127C soil temp must be sanitized");
    }

    @Test
    void diagnoseVessel_fallsBackGracefullyWhenMlServiceOffline() {
        UUID vesselId = UUID.randomUUID();
        Vessel vessel = Vessel.builder().id(vesselId).vesselLabel("Test Pot").build();
        VesselData vd = VesselData.builder()
                .vesselId(vesselId)
                .valTimestamp(LocalDateTime.now())
                .soilTemperature(21.0)
                .moisturePercent(12)
                .build();

        when(vessels.findById(vesselId)).thenReturn(Optional.of(vessel));
        when(vesselData.findByVesselIdAndValTimestampAfterOrderByValTimestampAsc(eq(vesselId), any()))
                .thenReturn(List.of(vd));
        when(mlClient.diagnosePlant(any())).thenReturn(Optional.empty());

        Map<String, Object> res = service.diagnoseVessel(vesselId, "", null);
        assertEquals("JAVA_FALLBACK_OFFLINE", res.get("provider"));
        assertEquals("MODERATE", res.get("urgency"));
    }

    @Test
    void diagnoseVessel_throwsWhenVesselMissing() {
        UUID missing = UUID.randomUUID();
        when(vessels.findById(missing)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFound.class, () -> service.diagnoseVessel(missing, "", null));
    }
}
