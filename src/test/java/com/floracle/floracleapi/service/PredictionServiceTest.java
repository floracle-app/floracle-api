package com.floracle.floracleapi.service;

import com.floracle.floracleapi.APIclients.MlPredictionClient;
import com.floracle.floracleapi.APIclients.MlPredictionClient.PredictRequest;
import com.floracle.floracleapi.APIclients.MlPredictionClient.PredictResponse;
import com.floracle.floracleapi.dto.PredictionResponseDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Plant;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.VesselData;
import com.floracle.floracleapi.model.WateringPrediction;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.repository.PlantRepository;
import com.floracle.floracleapi.repository.VesselDataRepository;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.WateringEventRepository;
import com.floracle.floracleapi.repository.WateringPredictionRepository;
import com.floracle.floracleapi.repository.ZoneDataRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PredictionServiceTest {

    private WateringPredictionRepository predictionRepository;
    private VesselRepository vesselRepository;
    private PlantRepository plantRepository;
    private VesselDataRepository vesselDataRepository;
    private ZoneDataRepository zoneDataRepository;
    private MlPredictionClient mlPredictionClient;
    private PredictionService predictionService;

    private UUID vesselId;
    private UUID plantId;
    private UUID zoneId;

    @BeforeEach
    void setUp() {
        predictionRepository = Mockito.mock(WateringPredictionRepository.class);
        vesselRepository = Mockito.mock(VesselRepository.class);
        plantRepository = Mockito.mock(PlantRepository.class);
        vesselDataRepository = Mockito.mock(VesselDataRepository.class);
        zoneDataRepository = Mockito.mock(ZoneDataRepository.class);
        mlPredictionClient = Mockito.mock(MlPredictionClient.class);

        predictionService = new PredictionService(
                predictionRepository,
                vesselRepository,
                plantRepository,
                vesselDataRepository,
                zoneDataRepository,
                mlPredictionClient
        );

        vesselId = UUID.randomUUID();
        plantId = UUID.randomUUID();
        zoneId = UUID.randomUUID();
    }

    @Test
    void getLatestWateringPrediction_FreshCache_SkipsMlService() {
        WateringPrediction cached = WateringPrediction.builder()
                .id(UUID.randomUUID())
                .vesselId(vesselId)
                .predictionTypeId(PredictionService.WATERING_PREDICTION_TYPE_ID)
                .predictedDate(LocalDate.now().plusDays(3))
                .predictedAt(LocalDateTime.now().minusMinutes(5))
                .confidence(BigDecimal.valueOf(0.91))
                .build();

        when(predictionRepository.findFirstByVesselIdOrderByPredictedAtDesc(vesselId))
                .thenReturn(Optional.of(cached));

        PredictionResponseDto result = predictionService.getLatestWateringPrediction(vesselId);

        assertNotNull(result);
        assertEquals(cached.getPredictedDate(), result.getPredictedDate());
        assertEquals(3L, result.getDaysRemaining());
        assertEquals("OPTIMAL", result.getStatus());
        verifyNoInteractions(mlPredictionClient);
        verify(predictionRepository, never()).save(any());
    }

    @Test
    void getLatestWateringPrediction_StaleCache_CallsMlAndSaves() {
        WateringPrediction stale = WateringPrediction.builder()
                .id(UUID.randomUUID())
                .vesselId(vesselId)
                .predictedDate(LocalDate.now().minusDays(1))
                .predictedAt(LocalDateTime.now().minusHours(2))
                .confidence(BigDecimal.valueOf(0.70))
                .build();

        Vessel vessel = Vessel.builder()
                .id(vesselId)
                .plantId(plantId)
                .zoneId(zoneId)
                .vesselSize(8)
                .soilType("Loam")
                .build();
        Plant plant = Plant.builder()
                .id(plantId)
                .moistureMin(25)
                .moistureMax(75)
                .wateringBenchmarkDays(7)
                .build();

        LocalDateTime now = LocalDateTime.now();
        List<VesselData> vesselReadings = List.of(
                VesselData.builder().vesselId(vesselId).valTimestamp(now.minusHours(4)).moisturePercent(60).rawMoisture(2100).build(),
                VesselData.builder().vesselId(vesselId).valTimestamp(now.minusMinutes(5)).moisturePercent(52).rawMoisture(2300).build()
        );
        List<ZoneData> zoneReadings = List.of(
                ZoneData.builder().zoneId(zoneId).valTimestamp(now.minusMinutes(5)).ambientTemperature(23.5).ambientHumidity(48.0).lux(350.0).build()
        );

        String targetDate = LocalDate.now().plusDays(2).toString();
        PredictResponse mlResp = PredictResponse.builder()
                .vesselId(vesselId.toString())
                .predictedDate(targetDate)
                .confidence(0.92)
                .hoursRemaining(48.5)
                .status("OPTIMAL")
                .tierUsed("TIER_3_HIST_GRADIENT_BOOSTING")
                .mlEngine("Scikit-Learn HistGradientBoostingRegressor")
                .build();

        when(predictionRepository.findFirstByVesselIdOrderByPredictedAtDesc(vesselId))
                .thenReturn(Optional.of(stale));
        when(vesselRepository.findById(vesselId)).thenReturn(Optional.of(vessel));
        when(plantRepository.findById(plantId)).thenReturn(Optional.of(plant));
        when(vesselDataRepository.findByVesselIdAndValTimestampAfterOrderByValTimestampAsc(eq(vesselId), any()))
                .thenReturn(vesselReadings);
        when(zoneDataRepository.findByZoneIdAndValTimestampAfterOrderByValTimestampAsc(eq(zoneId), any()))
                .thenReturn(zoneReadings);
        when(mlPredictionClient.predict(any(PredictRequest.class))).thenReturn(Optional.of(mlResp));
        when(predictionRepository.save(any(WateringPrediction.class))).thenAnswer(inv -> {
            WateringPrediction wp = inv.getArgument(0);
            wp.setId(UUID.randomUUID());
            return wp;
        });

        PredictionResponseDto dto = predictionService.getLatestWateringPrediction(vesselId);

        assertNotNull(dto);
        assertEquals(LocalDate.parse(targetDate), dto.getPredictedDate());
        assertEquals(48.5, dto.getHoursRemaining());
        assertEquals("TIER_3_HIST_GRADIENT_BOOSTING", dto.getTierUsed());
        assertEquals("Scikit-Learn HistGradientBoostingRegressor", dto.getMlEngine());

        ArgumentCaptor<WateringPrediction> captor = ArgumentCaptor.forClass(WateringPrediction.class);
        verify(predictionRepository).save(captor.capture());
        assertEquals(PredictionService.WATERING_PREDICTION_TYPE_ID, captor.getValue().getPredictionTypeId());
        assertEquals(0, BigDecimal.valueOf(0.92).setScale(4).compareTo(captor.getValue().getConfidence()));
    }

    @Test
    void generateAndSavePrediction_MlOffline_UsesOlsRegressionFallback() {
        Vessel vessel = Vessel.builder().id(vesselId).plantId(plantId).vesselSize(8).build();
        Plant plant = Plant.builder().id(plantId).moistureMin(20).moistureMax(80).wateringBenchmarkDays(7).build();

        LocalDateTime now = LocalDateTime.now();
        List<VesselData> dryingReadings = List.of(
                VesselData.builder().vesselId(vesselId).valTimestamp(now.minusHours(4)).moisturePercent(60).build(),
                VesselData.builder().vesselId(vesselId).valTimestamp(now.minusHours(2)).moisturePercent(50).build(),
                VesselData.builder().vesselId(vesselId).valTimestamp(now).moisturePercent(40).build()
        );

        when(vesselRepository.findById(vesselId)).thenReturn(Optional.of(vessel));
        when(plantRepository.findById(plantId)).thenReturn(Optional.of(plant));
        when(vesselDataRepository.findByVesselIdAndValTimestampAfterOrderByValTimestampAsc(eq(vesselId), any()))
                .thenReturn(dryingReadings);
        when(mlPredictionClient.predict(any())).thenReturn(Optional.empty());
        when(predictionRepository.save(any(WateringPrediction.class))).thenAnswer(inv -> inv.getArgument(0));

        PredictionResponseDto dto = predictionService.generateAndSavePrediction(vesselId);

        assertNotNull(dto);
        assertEquals("TIER_2_REGRESSION", dto.getTierUsed());
        assertEquals("Java-Analytical-Fallback", dto.getMlEngine());
        assertEquals("WATER_SOON", dto.getStatus());
        assertEquals(4.0, dto.getHoursRemaining(), 0.1);
    }

    @Test
    void generateAndSavePrediction_MlOfflineAndNoTelemetry_UsesColdStartFallback() {
        Vessel vessel = Vessel.builder().id(vesselId).plantId(plantId).vesselSize(8).build();
        Plant plant = Plant.builder().id(plantId).moistureMin(25).moistureMax(80).wateringBenchmarkDays(5).build();

        when(vesselRepository.findById(vesselId)).thenReturn(Optional.of(vessel));
        when(plantRepository.findById(plantId)).thenReturn(Optional.of(plant));
        when(vesselDataRepository.findByVesselIdAndValTimestampAfterOrderByValTimestampAsc(eq(vesselId), any()))
                .thenReturn(List.of());
        when(vesselDataRepository.findByVesselId(vesselId)).thenReturn(List.of());
        when(mlPredictionClient.predict(any())).thenReturn(Optional.empty());
        when(predictionRepository.save(any(WateringPrediction.class))).thenAnswer(inv -> inv.getArgument(0));

        PredictionResponseDto dto = predictionService.generateAndSavePrediction(vesselId);

        assertNotNull(dto);
        assertEquals("TIER_1_COLD_START", dto.getTierUsed());
        assertEquals("Java-Analytical-Fallback", dto.getMlEngine());
        assertEquals(LocalDate.now().plusDays(5), dto.getPredictedDate());
        assertEquals(0, BigDecimal.valueOf(0.65).setScale(4).compareTo(dto.getConfidence()));
    }

    @Test
    void generateAndSavePrediction_UnknownVessel_ThrowsResourceNotFound() {
        when(vesselRepository.findById(vesselId)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFound.class, () -> predictionService.generateAndSavePrediction(vesselId));
    }

    @Test
    void downsample_LongStream_CapsSizeAndPreservesEndpoints() {
        List<Integer> items = new ArrayList<>();
        for (int i = 0; i < 600; i++) {
            items.add(i);
        }

        List<Integer> sampled = PredictionService.downsample(items, 400);
        assertEquals(400, sampled.size());
        assertEquals(0, sampled.get(0));
        assertEquals(599, sampled.get(sampled.size() - 1));

        assertTrue(PredictionService.downsample(null, 10).isEmpty());
        List<Integer> small = List.of(1, 2, 3);
        assertEquals(small, PredictionService.downsample(small, 10));
    }

    @Test
    void generateAndSavePrediction_MlOfflineAndShortDryTelemetry_ReturnsNeedsWaterNow() {
        Vessel vessel = Vessel.builder().id(vesselId).plantId(plantId).vesselSize(6).build();
        Plant plant = Plant.builder().id(plantId).moistureMin(25).moistureMax(65).build();
        LocalDateTime now = LocalDateTime.now();
        List<VesselData> shortDryReadings = List.of(
                VesselData.builder().vesselId(vesselId).valTimestamp(now.minusMinutes(2)).moisturePercent(5).build(),
                VesselData.builder().vesselId(vesselId).valTimestamp(now).moisturePercent(5).build()
        );

        when(vesselRepository.findById(vesselId)).thenReturn(Optional.of(vessel));
        when(plantRepository.findById(plantId)).thenReturn(Optional.of(plant));
        when(vesselDataRepository.findByVesselIdAndValTimestampAfterOrderByValTimestampAsc(eq(vesselId), any()))
                .thenReturn(shortDryReadings);
        when(mlPredictionClient.predict(any())).thenReturn(Optional.empty());
        when(predictionRepository.save(any(WateringPrediction.class))).thenAnswer(inv -> inv.getArgument(0));

        PredictionResponseDto dto = predictionService.generateAndSavePrediction(vesselId);

        assertEquals("NEEDS_WATER_NOW", dto.getStatus());
        assertEquals(0.0, dto.getHoursRemaining());
        assertEquals(LocalDate.now(), dto.getPredictedDate());
    }

    @Test
    void generateAndSavePrediction_ManualWateringNewerThanDryReading_ResetsForecast() {
        WateringEventRepository wateringEvents = Mockito.mock(WateringEventRepository.class);
        PredictionService serviceWithEvents = new PredictionService(
                predictionRepository, vesselRepository, plantRepository,
                vesselDataRepository, zoneDataRepository, mlPredictionClient, wateringEvents);

        Vessel vessel = Vessel.builder().id(vesselId).plantId(plantId).vesselSize(8).build();
        Plant plant = Plant.builder().id(plantId).moistureMin(25).moistureMax(80).wateringBenchmarkDays(7).build();
        LocalDateTime now = LocalDateTime.now();
        List<VesselData> dryReadings = List.of(
                VesselData.builder().vesselId(vesselId).valTimestamp(now.minusHours(1)).moisturePercent(12).build()
        );
        com.floracle.floracleapi.model.WateringEvent justWatered = com.floracle.floracleapi.model.WateringEvent.builder()
                .vesselId(vesselId)
                .wateredAt(now.minusMinutes(2))
                .build();

        when(vesselRepository.findById(vesselId)).thenReturn(Optional.of(vessel));
        when(plantRepository.findById(plantId)).thenReturn(Optional.of(plant));
        when(vesselDataRepository.findByVesselIdAndValTimestampAfterOrderByValTimestampAsc(eq(vesselId), any()))
                .thenReturn(dryReadings);
        when(wateringEvents.findByVesselIdAndWateredAtAfterOrderByWateredAtAsc(eq(vesselId), any()))
                .thenReturn(List.of(justWatered));
        when(mlPredictionClient.predict(any())).thenReturn(Optional.empty());
        when(predictionRepository.save(any(WateringPrediction.class))).thenAnswer(inv -> inv.getArgument(0));

        PredictionResponseDto dto = serviceWithEvents.generateAndSavePrediction(vesselId);

        assertEquals("OPTIMAL", dto.getStatus());
        assertTrue(dto.getDaysRemaining() >= 6);
        ArgumentCaptor<PredictRequest> reqCaptor = ArgumentCaptor.forClass(PredictRequest.class);
        verify(mlPredictionClient).predict(reqCaptor.capture());
        assertNotNull(reqCaptor.getValue().getLastWateredAt());
    }
}

