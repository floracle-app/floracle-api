package com.floracle.floracleapi.service;

import com.floracle.floracleapi.APIclients.OpenMeteoClient;
import com.floracle.floracleapi.dto.ClimateDto;
import com.floracle.floracleapi.model.Climate;

import com.floracle.floracleapi.model.ZipCode;
import com.floracle.floracleapi.repository.ClimateRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Optional;


@Service
public class ClimateService {
    private final ClimateRepository climateRepository;
    private final ZipCodeService zipcodeService;
    private final OpenMeteoClient client;

    @Autowired
    public ClimateService(ClimateRepository climateRepository,ZipCodeService zipcodeService, OpenMeteoClient client) {
        this.climateRepository = climateRepository;
        this.zipcodeService = zipcodeService;
        this.client = client;
    }

    public Optional<Climate> getClimate(String id){
        return climateRepository.findById(id);
    }
    public List<Climate> getAllClimates(){
        return climateRepository.findAll();
    }
    public Climate saveClimate(Climate climate){
        return climateRepository.save(climate);
    }
    public void deleteClimate(Climate climate){
        climateRepository.delete(climate);
    }
    public Climate createClimate(String zipcodeString) {
        ZipCode zipCode = zipcodeService.getZipCodeData(zipcodeString);
        double latitude = zipCode.getLatitude();
        double longitude = zipCode.getLongitude();
        double roundedLat = Math.round(latitude * 2.0) / 2.0;
        double roundedLon = Math.round(longitude * 2.0) / 2.0;
        String regionId = String.format(Locale.US, "GRID_%.1f_%.1f", roundedLat, roundedLon);

        return this.getClimate(regionId).orElseGet(() -> {
            Climate climate = client.fetchHistoricalBaseline(roundedLat, roundedLon);
            return this.saveClimate(climate);
        });

    }

    public ClimateDto getClimateDto(Climate climate){
        return ClimateDto.builder()
                .winterSolarAvgMmol(climate.getWinterSolarAvg())
                .summerSolarAvgMmol(climate.getSummerSolarAvg())
                .minTempCelsius(climate.getMinTempC())
                .maxTempCelsius(climate.getMaxTempC())
                .build();
    }




}
