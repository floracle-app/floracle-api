package com.floracle.floracleapi.service;

import com.floracle.floracleapi.APIclients.OpenPlantbookClient;
import com.floracle.floracleapi.dto.PlantInfoDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class PlantLookupService {
    private final OpenPlantbookClient client;

    public PlantLookupService(OpenPlantbookClient client) {
        this.client = client;
    }

    public List<Map<String, Object>> search(String query) {
        Map<String, Object> body = client.search(query);
        List<Map<String, Object>> out = new ArrayList<>();
        if (body != null && body.get("results") instanceof List<?> results) {
            for (Object o : results) {
                if (o instanceof Map<?, ?> m) {
                    Object name = m.get("display_pid") != null ? m.get("display_pid") : m.get("alias");
                    out.add(Map.of(
                            "pid", String.valueOf(m.get("pid")),
                            "name", String.valueOf(name),
                            "category", String.valueOf(m.get("category"))));
                }
            }
        }
        return out;
    }

    public PlantInfoDto lookup(String pid) {
        Map<String, Object> d = client.detail(pid);
        if (d == null) throw new ResourceNotFound("Plant not found in Open Plantbook: " + pid);
        return PlantInfoDto.builder()
                .pid(str(d.get("pid")))
                .species(str(d.get("display_pid")))
                .commonName(str(d.get("alias")))
                .category(str(d.get("category")))
                .defaultPhotoUrl(str(d.get("image_url")))
                .lightMin(num(d.get("min_light_lux")))
                .lightMax(num(d.get("max_light_lux")))
                .moistureMin(num(d.get("min_soil_moist")))
                .moistureMax(num(d.get("max_soil_moist")))
                .humidityMin(num(d.get("min_env_humid")))
                .humidityMax(num(d.get("max_env_humid")))
                .tempMin(num(d.get("min_temp")))
                .tempMax(num(d.get("max_temp")))
                .build();
    }

    private static String str(Object o) { return o == null ? null : o.toString(); }

    private static Integer num(Object o) {
        return o instanceof Number n ? (int) Math.round(n.doubleValue()) : null;
    }
}