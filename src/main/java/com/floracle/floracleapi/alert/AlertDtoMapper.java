package com.floracle.floracleapi.alert;

import com.floracle.floracleapi.model.Plant;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.repository.PlantRepository;
import com.floracle.floracleapi.repository.VesselRepository;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Turns alerts into AlertDtos and adds the vessel's label and the plant's name. */
@Component
public class AlertDtoMapper {

    private final VesselRepository vessels;
    private final PlantRepository plants;

    public AlertDtoMapper(VesselRepository vessels, PlantRepository plants) {
        this.vessels = vessels;
        this.plants = plants;
    }

    public AlertDto toDto(VesselAlert alert) {
        return toDtos(List.of(alert)).get(0);
    }

    /** Looks up all vessels and plants in two queries, no matter how many alerts there are. */
    public List<AlertDto> toDtos(List<VesselAlert> alerts) {
        if (alerts.isEmpty()) {
            return List.of();
        }

        Set<UUID> vesselIds = new HashSet<>();
        for (VesselAlert a : alerts) {
            vesselIds.add(a.getVesselId());
        }

        Map<UUID, Vessel> vesselById = new HashMap<>();
        Set<UUID> plantIds = new HashSet<>();
        for (Vessel v : vessels.findAllById(vesselIds)) {
            vesselById.put(v.getId(), v);
            if (v.getPlant() != null) {
                plantIds.add(v.getPlant().getId());
            }
        }

        Map<UUID, String> plantNameById = new HashMap<>();
        for (Plant p : plants.findAllById(plantIds)) {
            plantNameById.put(p.getId(), p.getCommonName());
        }

        return alerts.stream().map(a -> {
            Vessel v = vesselById.get(a.getVesselId());
            String label = v == null ? null : v.getVesselLabel();
            String plantName = v == null || v.getPlant() == null ? null : plantNameById.get(v.getPlant().getId());
            return AlertDto.from(a, label, plantName);
        }).toList();
    }
}