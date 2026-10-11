package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.APIclients.OpenMeteoClient;
import com.floracle.floracleapi.model.Climate;
import com.floracle.floracleapi.service.ClimateService;
import com.floracle.floracleapi.service.PlantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/climate")
public class ClimateController {

    private final ClimateService climateService; //TODO FIX

    @Autowired
    public ClimateController(ClimateService climateService, OpenMeteoClient client){ //TODO FIX
        this.climateService = climateService;


    }


    @GetMapping(path = "/get-climate/{zip}")
    public Climate getClimate(@PathVariable String zip){
        double longitude = -73.6579;
        double latitude = 40.5883;


        Climate climate = client.fetchHistoricalBaseline(latitude, longitude);
        System.out.println(climate.toString());
        return climate;
    }

}

