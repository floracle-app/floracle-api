package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.APIclients.OpenMeteoClient;
import com.floracle.floracleapi.model.Climate;
import com.floracle.floracleapi.service.ClimateService;
import com.floracle.floracleapi.service.PlantService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(path = "/api/climate")
public class ClimateController {

    private final ClimateService climateService; //TODO FIX

    @Autowired
    public ClimateController(ClimateService climateService){ //TODO FIX
        this.climateService = climateService;
    }


    @GetMapping(path = "/get-climate/{zip}")
    public Climate getClimate(@PathVariable String zip){
        return climateService.createClimate(zip);
    }

    @GetMapping(path = "/get-climate/all")
    public List<Climate> getAllClimates(){
        return climateService.getAllClimates();
    }

}

