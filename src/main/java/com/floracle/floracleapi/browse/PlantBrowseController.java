package com.floracle.floracleapi.browse;

import com.floracle.floracleapi.model.Plant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * GET /api/plants/browse?lightMin=&lightMax=&tempMin=&tempMax=&petSafe=&minWateringDays=
 *                        &careLevel=&maxMoistureMin=&forgiving=
 * All parameters are optional. With none, it returns the first plants alphabetically.
 */
@RestController
@RequestMapping(path = "/api/plants/browse")
public class PlantBrowseController {

    private final PlantBrowseService service;

    public PlantBrowseController(PlantBrowseService service) {
        this.service = service;
    }

    @GetMapping
    public List<Plant> browse(@RequestParam(required = false) Integer lightMin,
                              @RequestParam(required = false) Integer lightMax,
                              @RequestParam(required = false) Integer tempMin,
                              @RequestParam(required = false) Integer tempMax,
                              @RequestParam(required = false) Boolean petSafe,
                              @RequestParam(required = false) Integer minWateringDays,
                              @RequestParam(required = false) String careLevel,
                              @RequestParam(required = false) Integer maxMoistureMin,
                              @RequestParam(required = false) Boolean forgiving) {
        return service.browse(new PlantBrowseFilter(
                lightMin, lightMax, tempMin, tempMax, petSafe, minWateringDays, careLevel,
                maxMoistureMin, forgiving));
    }
}