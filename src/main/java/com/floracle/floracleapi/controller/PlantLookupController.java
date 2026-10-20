package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.dto.PlantInfoDto;
import com.floracle.floracleapi.service.PlantLookupService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(path = "/api/plant-lookup")
public class PlantLookupController {
    private final PlantLookupService lookupService;

    public PlantLookupController(PlantLookupService lookupService) {
        this.lookupService = lookupService;
    }

    @GetMapping("/search")
    public List<Map<String, Object>> search(@RequestParam("q") String query) {
        return lookupService.search(query);
    }

    @GetMapping("/{pid}")
    public PlantInfoDto lookup(@PathVariable String pid) {
        return lookupService.lookup(pid);
    }
}