package com.floracle.floracleapi.service;

import com.floracle.floracleapi.model.Plant;
import com.floracle.floracleapi.repository.PlantRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class PlantService {

    private final PlantRepository plantRepository;

    public PlantService(PlantRepository plantRepository){
        this.plantRepository = plantRepository;
    }

    public List<Plant> getAll(){
        return plantRepository.findAll();
    }

    public Optional<Plant> findById(UUID id){
        return plantRepository.findById(id);
    }

    public Plant createPlant(Plant plant){
        if (plant.getId() != null) {
            Optional<Plant> existingPlant = this.findById(plant.getId());
            if (existingPlant.isPresent()) return existingPlant.get();
        }
        return plantRepository.save(plant);
    }

    public List<Plant> findByVesselId(UUID vesselId){
        return plantRepository.findByVesselId(vesselId);
    }

    public boolean deleteById(UUID id){
        if (!plantRepository.existsById(id)) return false;
        plantRepository.deleteById(id);
        return true;
    }
}
