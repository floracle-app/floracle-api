package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.dto.ZoneDataDto;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.service.ZoneDataService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(path = "/zone")
public class ZoneController {

    private final ZoneDataService zoneDataService;

    @Autowired
    public ZoneController(ZoneDataService zoneDataService){
        this.zoneDataService = zoneDataService;

    }


    @PostMapping(path = "/update")
    public ZoneData receiveReading(@RequestBody ZoneDataDto data){

        System.out.printf("Soil Moisture: %d", data.getConvertedValue());
        System.out.println("%");

        System.out.println(data.toString());
        return zoneDataService.createZoneData(data);

    }

    @GetMapping(value = "/getData/{id}")
    public List<ZoneData> viewData(@PathVariable long id) {
        return zoneDataService.getAll(id);
    }

}
