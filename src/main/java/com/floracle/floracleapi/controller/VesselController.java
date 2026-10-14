package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.dto.VesselDto;
import com.floracle.floracleapi.dto.ZoneDataDto;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.service.VesselService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/vessels")
public class VesselController {

    private final VesselService vesselService;

    @Autowired
    public VesselController(VesselService vesselService) {
        this.vesselService = vesselService;
    }

    @PostMapping("/create")
    public ResponseEntity<Vessel> createVessel(@RequestBody VesselDto vessel) {
        Vessel savedVessel = vesselService.createVessel(vessel);
        return ResponseEntity.ok(savedVessel);
    }

    @GetMapping("/zone/{zoneId}")
    public ResponseEntity<List<Vessel>> getVesselsByZone(@PathVariable UUID zoneId) {
        return ResponseEntity.ok(vesselService.getVesselsByZone(zoneId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Vessel> getVesselById(@PathVariable UUID id) {
        return ResponseEntity.ok(vesselService.getVesselById(id));
    }

//    @PostMapping(path = "/update")
//    public ZoneData receiveReading(@RequestBody ZoneDataDto data) {
//
//        return zoneDataService.createZoneData(data);
//
//    }
//
//    @GetMapping(value = "/getData/{id}")
//    public List<ZoneData> viewData(@PathVariable long id) {
//        return zoneDataService.getAll(id);
//    }
}
