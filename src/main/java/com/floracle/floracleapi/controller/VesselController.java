package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.repository.VesselRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/vessels")
public class VesselController {

    @Autowired
    private VesselRepository vesselRepository;

    @PostMapping
    public ResponseEntity<Vessel> createVessel(@RequestBody Vessel vessel) {
        Vessel savedVessel = vesselRepository.save(vessel);
        return ResponseEntity.ok(savedVessel);
    }

    @GetMapping("/zone/{zoneId}")
    public ResponseEntity<List<Vessel>> getVesselsByZone(@PathVariable UUID zoneId) {
        return ResponseEntity.ok(vesselRepository.findByZoneId(zoneId));
    }
}
