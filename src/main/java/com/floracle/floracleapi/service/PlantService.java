package com.floracle.floracleapi.service;

import com.floracle.floracleapi.model.Plant;
import com.floracle.floracleapi.repository.PlantRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class PlantService {

    private final PlantRepository plantRepository;

    @Autowired
    public PlantService(PlantRepository plantRepository){
        this.plantRepository = plantRepository;
    }

    public List<Plant> getAll(){
        return plantRepository.findAll();
    }

    public Optional<Plant> findById(String id){
        return plantRepository.findById(id);
    }

    public Plant createPlant(Plant plant){
        Optional<Plant> existingPlant = this.findById(plant.getPlantId());
        return existingPlant.orElseGet(() -> plantRepository.save(plant));

    }


}
