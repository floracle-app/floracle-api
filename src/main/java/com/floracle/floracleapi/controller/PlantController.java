package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Plant;
import com.floracle.floracleapi.service.PlantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import java.util.List;

import java.util.UUID;

@RestController
@RequestMapping(path = "/api/plants")
public class PlantController {

    private final PlantService plantService;

    @Autowired
    public PlantController(PlantService plantService){
        this.plantService = plantService;
    }

    @PostMapping
    public Plant newPlant(@RequestBody Plant plant){
        return plantService.createPlant(plant);
    }

        @GetMapping("/search")
    public List<Plant> searchPlants(@RequestParam String q){
        return plantService.search(q);
    }

    @GetMapping("/{id}")
    public Plant getPlant(@PathVariable UUID id){
        return plantService.findById(id).orElseThrow(() -> new ResourceNotFound("Plant not found"));
    }

    @PostMapping("/from-lookup/{pid}")
    public Plant fromLookup(@PathVariable String pid){
    Plant p = plantService.getOrCreateFromLookup(pid);
    if (p == null) throw new ResourceNotFound("Plant not found");
    return p;
}


    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePlant(@PathVariable UUID id){
        if (!plantService.deleteById(id)) throw new ResourceNotFound("Plant not found");
    }
}
