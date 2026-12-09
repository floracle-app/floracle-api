package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.dto.CreateVesselDto;
import com.floracle.floracleapi.dto.VesselCareStatusDto;
import com.floracle.floracleapi.dto.VesselDataDto;
import com.floracle.floracleapi.dto.VesselDto;
import com.floracle.floracleapi.dto.VesselHistoryReadingDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.VesselData;
import com.floracle.floracleapi.service.VesselDataService;
import com.floracle.floracleapi.service.VesselService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.floracle.floracleapi.service.VesselDeletionService;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/vessels")
public class VesselController {
    private static final Logger logger = LoggerFactory.getLogger(VesselController.class);
    private final VesselService vesselService;
    private final VesselDataService vesselDataService;

    private final VesselDeletionService vesselDeletionService;

    @Autowired
    public VesselController(VesselService vesselService, VesselDataService vesselDataService,
                            VesselDeletionService vesselDeletionService) {
        this.vesselService = vesselService;
        this.vesselDataService = vesselDataService;
        this.vesselDeletionService = vesselDeletionService;
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteVessel(@PathVariable UUID id, @RequestParam UUID userId) {
        try {
            vesselDeletionService.delete(userId, id);
            return ResponseEntity.noContent().build();
        } catch (ResourceNotFound e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/create")
    public ResponseEntity<Vessel> createVessel(@RequestBody CreateVesselDto vessel) {
        System.out.println("got here: create controller");
        Vessel savedVessel = vesselService.createVessel(vessel);
        return ResponseEntity.ok(savedVessel);
    }

    public record MoveZoneRequest(UUID zoneId) {}

    @PutMapping("/{id}/zone")
    public ResponseEntity<Vessel> moveVessel(@PathVariable UUID id, @RequestBody MoveZoneRequest req) {
        if (req == null || req.zoneId() == null) {
            return ResponseEntity.badRequest().build();
        }
        try {
            return ResponseEntity.ok(vesselService.moveToZone(id, req.zoneId()));
        } catch (ResourceNotFound e) {
            return ResponseEntity.notFound().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        }
    }

    @GetMapping("/zone/{zoneId}")
    public ResponseEntity<List<Vessel>> getVesselsByZone(@PathVariable UUID zoneId) {
        return ResponseEntity.ok(vesselService.getVesselsByZone(zoneId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Vessel> getVesselById(@PathVariable UUID id) {
        return ResponseEntity.ok(vesselService.getVesselById(id));
    }

    @PostMapping(path = "/update")
    public VesselData receiveReading(@RequestBody VesselDataDto data) {
        logger.info("The payload: " + String.valueOf(data));
        return vesselDataService.createVesselData(data);

    }

    @GetMapping(value = "/getData/{id}")
    public List<VesselData> viewData(@PathVariable UUID id) {
        return vesselDataService.getAll(id);
    }
    @GetMapping(value = "/getData/sensor/{sensorId}")
    public List<VesselData> getLatestBySensor(@PathVariable String sensorId) {
        return vesselDataService.findLatestBySensor(sensorId);
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<List<VesselHistoryReadingDto>> getVesselHistory(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "7") int days) {
        return ResponseEntity.ok(vesselDataService.getHistoricalReadings(id, days));
    }

    @GetMapping("/{id}/status")
    public ResponseEntity<VesselCareStatusDto> getVesselCareStatus(@PathVariable UUID id) {
        return ResponseEntity.ok(vesselDataService.getVesselCareStatus(id));
    }




}
