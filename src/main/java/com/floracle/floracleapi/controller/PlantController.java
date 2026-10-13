package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Plant;
import com.floracle.floracleapi.service.PlantService;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import java.util.List;

import java.util.UUID;

@RestController
@RequestMapping(path = "/api/plants")
public class PlantController {

    private final PlantService plantService;

    public PlantController(PlantService plantService){
        this.plantService = plantService;
    }

    @PostMapping
    public Plant newPlant(@RequestBody Plant plant){
        return plantService.createPlant(plant);
    }

    @GetMapping("/{id}")
    public Plant getPlant(@PathVariable UUID id){
        return plantService.findById(id).orElseThrow(() -> new ResourceNotFound("Plant not found"));
    }
    @GetMapping("/vessel/{vesselId}")
    public List<Plant> getPlantsByVessel(@PathVariable UUID vesselId){
        return plantService.findByVesselId(vesselId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePlant(@PathVariable UUID id){
        if (!plantService.deleteById(id)) throw new ResourceNotFound("Plant not found");
    }
}
