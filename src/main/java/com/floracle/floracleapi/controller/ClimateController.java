package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.APIclients.OpenMeteoClient;
import com.floracle.floracleapi.model.Climate;
import com.floracle.floracleapi.service.PlantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/climate")
public class ClimateController {

    private final PlantService plantService; //TODO FIX
    private final OpenMeteoClient client;
    @Autowired
    public ClimateController(PlantService plantService, OpenMeteoClient client){ //TODO FIX
        this.plantService = plantService;
        this.client = client;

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

