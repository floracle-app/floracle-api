package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.VesselCareStatusDto;
import com.floracle.floracleapi.dto.VesselHistoryReadingDto;
import com.floracle.floracleapi.model.Plant;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.VesselData;
import com.floracle.floracleapi.model.WateringPrediction;
import com.floracle.floracleapi.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class VesselDataServiceTest {

    private VesselDataRepository vesselDataRepository;
    private VesselSensorRepository vesselSensorRepository;
    private VesselRepository vesselRepository;
    private PlantRepository plantRepository;
    private ZoneDataRepository zoneDataRepository;
    private WateringPredictionRepository predictionRepository;
    private PredictionService predictionService;
    private VesselDataService vesselDataService;

    private UUID vesselId;
    private UUID plantId;
    private UUID zoneId;

    @BeforeEach
    void setUp() {
        vesselDataRepository = Mockito.mock(VesselDataRepository.class);
        vesselSensorRepository = Mockito.mock(VesselSensorRepository.class);
        vesselRepository = Mockito.mock(VesselRepository.class);
        plantRepository = Mockito.mock(PlantRepository.class);
        zoneDataRepository = Mockito.mock(ZoneDataRepository.class);
        predictionRepository = Mockito.mock(WateringPredictionRepository.class);
        predictionService = Mockito.mock(PredictionService.class);

        vesselDataService = new VesselDataService(
                vesselDataRepository,
                vesselSensorRepository,
                vesselRepository,
                plantRepository,
                zoneDataRepository,
                predictionRepository,
                predictionService
        );

        vesselId = UUID.randomUUID();
        plantId = UUID.randomUUID();
        zoneId = UUID.randomUUID();
    }

    @Test
    void getHistoricalReadings_ReturnsOrderedChronologicalReadings() {
        Vessel vessel = Vessel.builder().id(vesselId).zoneId(zoneId).build();
        when(vesselRepository.findById(vesselId)).thenReturn(Optional.of(vessel));

        LocalDateTime now = LocalDateTime.now();
        List<VesselData> readings = List.of(
                VesselData.builder().vesselId(vesselId).valTimestamp(now.minusHours(48)).moisturePercent(75).soilTemperature(21.0).build(),
                VesselData.builder().vesselId(vesselId).valTimestamp(now.minusHours(24)).moisturePercent(68).soilTemperature(21.5).build(),
                VesselData.builder().vesselId(vesselId).valTimestamp(now).moisturePercent(60).soilTemperature(22.0).build()
        );
        when(vesselDataRepository.findByVesselIdAndValTimestampAfterOrderByValTimestampAsc(eq(vesselId), any()))
                .thenReturn(readings);

        List<VesselHistoryReadingDto> history = vesselDataService.getHistoricalReadings(vesselId, 7);

        assertEquals(3, history.size());
        assertEquals(75, history.get(0).getMoisturePercent());
        assertEquals(60, history.get(2).getMoisturePercent());
    }

    @Test
    void getVesselCareStatus_OptimalConditions() {
        Vessel vessel = Vessel.builder().id(vesselId).plantId(plantId).zoneId(zoneId).vesselLabel("Living Room Pot").build();
        Plant plant = Plant.builder()
                .id(plantId)
                .commonName("Monstera Deliciosa")
                .species("Monstera deliciosa")
                .moistureMin(25)
                .moistureMax(70)
                .tempMin(15)
                .tempMax(30)
                .build();

        VesselData data = VesselData.builder()
                .vesselId(vesselId)
                .valTimestamp(LocalDateTime.now())
                .moisturePercent(55)
                .soilTemperature(22.0)
                .build();

        WateringPrediction prediction = WateringPrediction.builder()
                .id(UUID.randomUUID())
                .vesselId(vesselId)
                .predictedDate(LocalDate.now().plusDays(3))
                .confidence(BigDecimal.valueOf(0.95))
                .build();

        when(vesselRepository.findById(vesselId)).thenReturn(Optional.of(vessel));
        when(plantRepository.findById(plantId)).thenReturn(Optional.of(plant));
        when(vesselDataRepository.findFirstByVesselIdOrderByValTimestampDesc(vesselId)).thenReturn(Optional.of(data));
        when(predictionRepository.findFirstByVesselIdOrderByPredictedAtDesc(vesselId)).thenReturn(Optional.of(prediction));

        VesselCareStatusDto status = vesselDataService.getVesselCareStatus(vesselId);

        assertNotNull(status);
        assertEquals("OPTIMAL", status.getOverallStatus());
        assertEquals("IDEAL", status.getMoisture().getStatus());
        assertEquals("Well watered", status.getMoisture().getLabel());
        assertEquals(55, status.getMoisture().getCurrent());
        assertNotNull(status.getWateringPrediction());
        assertEquals(3L, status.getWateringPrediction().getDaysRemaining());
    }

    @Test
    void getVesselCareStatus_ThirstyPlant_TriggersAttentionNeeded() {
        Vessel vessel = Vessel.builder().id(vesselId).plantId(plantId).zoneId(zoneId).vesselLabel("Desk Pothos").build();
        Plant plant = Plant.builder()
                .id(plantId)
                .commonName("Golden Pothos")
                .species("Epipremnum aureum")
                .moistureMin(25)
                .moistureMax(70)
                .build();

        VesselData data = VesselData.builder()
                .vesselId(vesselId)
                .valTimestamp(LocalDateTime.now())
                .moisturePercent(18) // Below minimum 25%
                .soilTemperature(21.0)
                .build();

        when(vesselRepository.findById(vesselId)).thenReturn(Optional.of(vessel));
        when(plantRepository.findById(plantId)).thenReturn(Optional.of(plant));
        when(vesselDataRepository.findFirstByVesselIdOrderByValTimestampDesc(vesselId)).thenReturn(Optional.of(data));

        VesselCareStatusDto status = vesselDataService.getVesselCareStatus(vesselId);

        assertNotNull(status);
        assertEquals("ATTENTION_NEEDED", status.getOverallStatus());
        assertEquals("TOO_LOW", status.getMoisture().getStatus());
        assertEquals("Thirsty", status.getMoisture().getLabel());
    }

    @Test
    void getVesselCareStatus_MissingPrediction_FallsBackToPredictionService() {
        Vessel vessel = Vessel.builder().id(vesselId).plantId(plantId).zoneId(zoneId).vesselLabel("Lobby Fig").build();
        Plant plant = Plant.builder().id(plantId).commonName("Fiddle Leaf Fig").moistureMin(30).moistureMax(75).build();
        com.floracle.floracleapi.dto.PredictionResponseDto mlPred = com.floracle.floracleapi.dto.PredictionResponseDto.builder()
                .vesselId(vesselId)
                .predictedDate(java.time.LocalDate.now().plusDays(2))
                .daysRemaining(2L)
                .confidence(java.math.BigDecimal.valueOf(0.88))
                .status("OPTIMAL")
                .build();

        when(vesselRepository.findById(vesselId)).thenReturn(Optional.of(vessel));
        when(plantRepository.findById(plantId)).thenReturn(Optional.of(plant));
        when(predictionRepository.findFirstByVesselIdOrderByPredictedAtDesc(vesselId)).thenReturn(Optional.empty());
        when(predictionService.getLatestWateringPrediction(vesselId)).thenReturn(mlPred);

        VesselCareStatusDto status = vesselDataService.getVesselCareStatus(vesselId);

        assertNotNull(status);
        assertNotNull(status.getWateringPrediction());
        assertEquals(2L, status.getWateringPrediction().getDaysRemaining());
        assertEquals(0.88, status.getWateringPrediction().getConfidence());
        assertEquals("OPTIMAL", status.getWateringPrediction().getStatus());
    }

    @Test
    void getVesselCareStatus_DisconnectedSoilTempProbe_FallsBackToZoneAmbientTemp() {
        Vessel vessel = Vessel.builder().id(vesselId).plantId(plantId).zoneId(zoneId).vesselLabel("Monster-a").build();
        Plant plant = Plant.builder()
                .id(plantId)
                .commonName("Monstera")
                .moistureMin(25)
                .moistureMax(70)
                .tempMin(15)
                .tempMax(30)
                .build();

        VesselData disconnectedProbeData = VesselData.builder()
                .vesselId(vesselId)
                .valTimestamp(LocalDateTime.now())
                .moisturePercent(55)
                .soilTemperature(-127.0) // DS18B20 disconnected fault
                .build();

        com.floracle.floracleapi.model.ZoneData healthyZone = com.floracle.floracleapi.model.ZoneData.builder()
                .zoneId(zoneId)
                .valTimestamp(LocalDateTime.now())
                .ambientTemperature(24.0)
                .ambientHumidity(50.0)
                .lux(3000.0)
                .build();

        when(vesselRepository.findById(vesselId)).thenReturn(Optional.of(vessel));
        when(plantRepository.findById(plantId)).thenReturn(Optional.of(plant));
        when(vesselDataRepository.findFirstByVesselIdOrderByValTimestampDesc(vesselId))
                .thenReturn(Optional.of(disconnectedProbeData));
        when(zoneDataRepository.findFirstByZoneIdOrderByValTimestampDesc(zoneId))
                .thenReturn(Optional.of(healthyZone));

        VesselCareStatusDto status = vesselDataService.getVesselCareStatus(vesselId);

        assertEquals("OPTIMAL", status.getOverallStatus());
        assertEquals("IDEAL", status.getTemperature().getStatus());
        assertEquals(24.0, status.getTemperature().getCurrent().doubleValue(), 0.01);
    }
}

