package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Plant;
import com.floracle.floracleapi.service.PlantService;
import com.floracle.floracleapi.service.ZoneDataService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@RestController
@RequestMapping(path = "/plant")
public class PlantController {

    private final PlantService plantService;

    @Autowired
    public PlantController(PlantService plantService){
        this.plantService = plantService;

    }


    @PostMapping(path= "/add")
    public Plant newPlant(@RequestBody Plant plant){
        System.out.println(plant.toString());
        return plantService.createPlant(plant);
    }

    @GetMapping(path = "/getPlant/{id}")
    public Plant getPlant(@PathVariable String id){
        return plantService.findById(id).orElseThrow(() -> new ResourceNotFound("Plant not found"));
    }

}
