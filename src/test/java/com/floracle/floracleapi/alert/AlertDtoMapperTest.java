package com.floracle.floracleapi.alert;

import com.floracle.floracleapi.model.Plant;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.repository.PlantRepository;
import com.floracle.floracleapi.repository.VesselRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AlertDtoMapperTest {

    private final VesselRepository vessels = mock(VesselRepository.class);
    private final PlantRepository plants = mock(PlantRepository.class);
    private final AlertDtoMapper mapper = new AlertDtoMapper(vessels, plants);

    private final UUID vesselId = UUID.randomUUID();
    private final UUID plantId = UUID.randomUUID();

    private VesselAlert alertFor(UUID vessel) {
        VesselAlert a = new VesselAlert();
        a.setVesselId(vessel);
        a.setType(AlertType.LOW_MOISTURE);
        a.setSeverity(AlertType.LOW_MOISTURE.getSeverity());
        a.setMessage("Soil is too dry");
        return a;
    }

    @Test
    void addsTheVesselLabelAndPlantName() {
        when(vessels.findAllById(anyIterable())).thenReturn(List.of(
                Vessel.builder().id(vesselId)
                        .plant(Plant.builder().id(plantId).build())
                        .zone(Zone.builder().id(UUID.randomUUID()).build())
                        .vesselLabel("Birdie").build()));
        when(plants.findAllById(anyIterable())).thenReturn(List.of(
                Plant.builder().id(plantId).commonName("Monstera").build()));

        AlertDto dto = mapper.toDto(alertFor(vesselId));

        assertEquals("Birdie", dto.vesselLabel());
        assertEquals("Monstera", dto.plantName());
        assertEquals("Soil is too dry", dto.message());
    }

    @Test
    void leavesNamesEmptyWhenTheVesselHasNoPlant() {
        when(vessels.findAllById(anyIterable())).thenReturn(List.of(
                Vessel.builder().id(vesselId)
                        .zone(Zone.builder().id(UUID.randomUUID()).build())
                        .vesselLabel("Birdie").build()));
        when(plants.findAllById(anyIterable())).thenReturn(List.of());

        AlertDto dto = mapper.toDto(alertFor(vesselId));

        assertEquals("Birdie", dto.vesselLabel());
        assertNull(dto.plantName());
    }

    @Test
    void leavesNamesEmptyWhenTheVesselIsGone() {
        when(vessels.findAllById(anyIterable())).thenReturn(List.of());
        when(plants.findAllById(anyIterable())).thenReturn(List.of());

        AlertDto dto = mapper.toDto(alertFor(vesselId));

        assertNull(dto.vesselLabel());
        assertNull(dto.plantName());
    }

    @Test
    void anEmptyListGivesAnEmptyList() {
        assertTrue(mapper.toDtos(List.of()).isEmpty());
    }
}