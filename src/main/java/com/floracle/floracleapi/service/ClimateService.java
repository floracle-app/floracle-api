package com.floracle.floracleapi.service;

import com.floracle.floracleapi.APIclients.OpenMeteoClient;
import com.floracle.floracleapi.dto.ZoneDataDto;
import com.floracle.floracleapi.model.Climate;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.repository.ClimateRepository;
import com.floracle.floracleapi.repository.ZoneDataRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;


@Service
public class ClimateService {
    private final ClimateRepository climateRepository;
    private final OpenMeteoClient client;

    @Autowired
    public ClimateService(ClimateRepository climateRepository, OpenMeteoClient client) {
        this.climateRepository = climateRepository;
        this.client = client;
    }

    public Optional<Climate> getAll(String id){
        return climateRepository.findById(id);
    }

    //    public Optional<ZoneData> getZoneData(Long id){
//        return zoneDataRepository.findById(id);
//    }
    public Climate saveClimate(Climate climate){
        return climateRepository.save(climate);
    }
    public void deleteClimate(Climate climate){
        climateRepository.delete(climate);
    }
    public Climate createClimate(String zipcode){

    }

}
