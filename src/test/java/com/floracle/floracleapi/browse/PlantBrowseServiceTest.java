package com.floracle.floracleapi.browse;

import com.floracle.floracleapi.model.Plant;
import com.floracle.floracleapi.repository.PlantRepository;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlantBrowseServiceTest {

    private final PlantRepository repo = mock(PlantRepository.class);
    private final PlantBrowseService service = new PlantBrowseService(repo);

    private static Plant plant(String name) {
        return Plant.builder().commonName(name).build();
    }

    private List<String> browse(PlantBrowseFilter filter, Plant... all) {
        when(repo.findAll()).thenReturn(List.of(all));
        return service.browse(filter).stream().map(Plant::getCommonName).toList();
    }

    @Test
    void noFilter_returnsEveryPlantSortedByNameIgnoringCase() {
        List<String> names = browse(PlantBrowseFilter.none(),
                plant("cherry"), plant("Apple"), plant("banana"));

        assertEquals(List.of("Apple", "banana", "cherry"), names);
    }

    @Test
    void light_keepsPlantsWhoseRangeOverlapsTheWantedRange() {
        Plant lowLight = Plant.builder().commonName("Low").lightMin(500).lightMax(2000).build();
        Plant medium = Plant.builder().commonName("Medium").lightMin(1500).lightMax(5000).build();
        Plant bright = Plant.builder().commonName("Bright").lightMin(8000).lightMax(20000).build();

        List<String> names = browse(
                new PlantBrowseFilter(1000, 3000, null, null, null, null, null), lowLight, medium, bright);

        assertEquals(List.of("Low", "Medium"), names);
    }

    @Test
    void light_canBeOpenEnded() {
        Plant lowLight = Plant.builder().commonName("Low").lightMin(500).lightMax(2000).build();
        Plant bright = Plant.builder().commonName("Bright").lightMin(8000).lightMax(20000).build();

        List<String> names = browse(
                new PlantBrowseFilter(6000, null, null, null, null, null, null), lowLight, bright);

        assertEquals(List.of("Bright"), names);
    }

    @Test
    void aPlantWithoutALightRangeIsLeftOutOnlyWhenLightIsAsked() {
        Plant unknown = plant("Unknown");

        assertEquals(List.of(),
                browse(new PlantBrowseFilter(1000, 3000, null, null, null, null, null), unknown));
        assertEquals(List.of("Unknown"), browse(PlantBrowseFilter.none(), unknown));
    }

    @Test
    void temperature_keepsPlantsWhoseRangeOverlaps() {
        Plant cool = Plant.builder().commonName("Cool").tempMin(5).tempMax(15).build();
        Plant warm = Plant.builder().commonName("Warm").tempMin(18).tempMax(30).build();

        List<String> names = browse(
                new PlantBrowseFilter(null, null, 20, 25, null, null, null), cool, warm);

        assertEquals(List.of("Warm"), names);
    }

    @Test
    void petSafe_leavesOutPoisonousAndUnknownPlants() {
        Plant safe = Plant.builder().commonName("Safe").poisonousToPets(false).build();
        Plant poisonous = Plant.builder().commonName("Poisonous").poisonousToPets(true).build();
        Plant unknown = plant("Unknown");

        List<String> names = browse(
                new PlantBrowseFilter(null, null, null, null, true, null, null), safe, poisonous, unknown);

        assertEquals(List.of("Safe"), names);
    }

    @Test
    void minWateringDays_keepsPlantsThatCanGoAtLeastThatLong() {
        Plant thirsty = Plant.builder().commonName("Thirsty").wateringBenchmarkDays(3).build();
        Plant easygoing = Plant.builder().commonName("Easygoing").wateringBenchmarkDays(14).build();
        Plant unknown = plant("Unknown");

        List<String> names = browse(
                new PlantBrowseFilter(null, null, null, null, null, 10, null), thirsty, easygoing, unknown);

        assertEquals(List.of("Easygoing"), names);
    }

    @Test
    void careLevel_matchesIgnoringCase() {
        Plant easy = Plant.builder().commonName("Easy").careLevel("Easy").build();
        Plant hard = Plant.builder().commonName("Hard").careLevel("Hard").build();

        List<String> names = browse(
                new PlantBrowseFilter(null, null, null, null, null, null, " easy "), easy, hard);

        assertEquals(List.of("Easy"), names);
    }

    @Test
    void conditionsCombine() {
        Plant match = Plant.builder().commonName("Match")
                .lightMin(1000).lightMax(4000).poisonousToPets(false).build();
        Plant notPetSafe = Plant.builder().commonName("NotPetSafe")
                .lightMin(1000).lightMax(4000).poisonousToPets(true).build();

        List<String> names = browse(
                new PlantBrowseFilter(1500, 2500, null, null, true, null, null), match, notPetSafe);

        assertEquals(List.of("Match"), names);
    }
    @Test
    void forgiving_keepsOnlyPlantsWithWideLightAndMoistureTolerance() {
        Plant tolerant = Plant.builder().commonName("Tolerant")
                .lightMin(1000).lightMax(1000 + PlantBrowseService.MIN_LIGHT_SPREAD)
                .moistureMin(10).moistureMax(10 + PlantBrowseService.MIN_MOISTURE_SPREAD).build();
        Plant fussy = Plant.builder().commonName("Fussy")
                .lightMin(1000).lightMax(1000 + PlantBrowseService.MIN_LIGHT_SPREAD)
                .moistureMin(40).moistureMax(40 + PlantBrowseService.MIN_MOISTURE_SPREAD - 1).build();

        List<String> names = browse(
                new PlantBrowseFilter(null, null, null, null, null, null, null, null, true),
                tolerant, fussy);

        assertEquals(List.of("Tolerant"), names);
    }

    @Test
    void forgiving_leavesOutPlantsWithMissingRanges() {
        Plant noMoisture = Plant.builder().commonName("NoMoisture").lightMin(0).lightMax(50000).build();

        List<String> names = browse(
                new PlantBrowseFilter(null, null, null, null, null, null, null, null, true), noMoisture);

        assertEquals(List.of(), names);
    }

    @Test
    void forgivingOff_doesNotFilter() {
        Plant noRanges = Plant.builder().commonName("Plain").build();

        List<String> names = browse(
                new PlantBrowseFilter(null, null, null, null, null, null, null, null, false), noRanges);

        assertEquals(List.of("Plain"), names);
    }
    @Test
    void maxMoistureMin_keepsPlantsThatAreHappyWithDrierSoil() {
        Plant dryLover = Plant.builder().commonName("DryLover").moistureMin(10).moistureMax(45).build();
        Plant thirsty = Plant.builder().commonName("Thirsty").moistureMin(40).moistureMax(75).build();
        Plant unknown = plant("Unknown");

        List<String> names = browse(
                new PlantBrowseFilter(null, null, null, null, null, null, null, 15),
                dryLover, thirsty, unknown);

        assertEquals(List.of("DryLover"), names);
    }
    @Test
    void resultsAreCappedAtTheMaximum() {
        List<Plant> many = new ArrayList<>();
        for (int i = 0; i < PlantBrowseService.MAX_RESULTS + 10; i++) {
            many.add(plant(String.format("Plant %03d", i)));
        }
        when(repo.findAll()).thenReturn(many);

        assertEquals(PlantBrowseService.MAX_RESULTS, service.browse(PlantBrowseFilter.none()).size());
    }
}