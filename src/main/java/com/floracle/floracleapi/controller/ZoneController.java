package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.dto.ZoneDataDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.model.ZoneSensor;
import com.floracle.floracleapi.repository.ZoneRepository;
import com.floracle.floracleapi.service.ZoneDataService;
import com.floracle.floracleapi.service.ZoneService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(path = "/api/zones")
public class ZoneController {

    private final ZoneDataService zoneDataService;
    private final ZoneRepository zoneRepository;
    private final ZoneService zoneService;

    /** sensorId is optional: the MAC of the room sensor to pair to the new zone. */
    public record CreateZoneRequest(UUID userId, String name, String sensorId) {}

    public record PairSensorRequest(String sensorId) {}

    @Autowired
    public ZoneController(ZoneDataService zoneDataService, ZoneRepository zoneRepository,
                          ZoneService zoneService) {
        this.zoneDataService = zoneDataService;
        this.zoneRepository = zoneRepository;
        this.zoneService = zoneService;
    }

    //I added this endpoint to create a zone for a user.
    @PostMapping("/create")
    public ResponseEntity<Zone> createZone(@RequestBody CreateZoneRequest req) {
        if (req.userId() == null || req.name() == null || req.name().isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        Zone saved = zoneRepository.save(
                Zone.builder().userId(req.userId()).name(req.name().trim()).build());
        if (req.sensorId() != null && !req.sensorId().isBlank()) {
            zoneService.pairSensor(saved.getId(), req.sensorId());
        }
        return ResponseEntity.ok(saved);
    }

    /** Pairs a room sensor to an existing zone. Readings it already sent are given this zone. */
    @PutMapping("/{zoneId}/sensor")
    public ResponseEntity<ZoneSensor> pairSensor(@PathVariable UUID zoneId,
                                                 @RequestBody PairSensorRequest req) {
        if (req == null || req.sensorId() == null || req.sensorId().isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        try {
            return ResponseEntity.ok(zoneService.pairSensor(zoneId, req.sensorId()));
        } catch (ResourceNotFound e) {
            return ResponseEntity.notFound().build();
        }
    }

    //I added this endpoint to get all zones for a user.
    @GetMapping("/user/{userId}")
    public ResponseEntity<List<Zone>> getZonesForUser(@PathVariable UUID userId) {
        return ResponseEntity.ok(zoneRepository.getZonesByUserId(userId));
    }

    @PostMapping(path = "/update")
    public ZoneData receiveReading(@RequestBody ZoneDataDto data) {

        return zoneDataService.createZoneData(data);

    }

    @PostMapping(path = "/test")
    public void receiveReading(@RequestBody String rawJson) {

        System.out.println(rawJson);

    }

    @GetMapping(value = "/getData/{id}")
    public List<ZoneData> viewData(@PathVariable UUID id) {
        return zoneDataService.getAll(id);
    }

    @GetMapping(value = "/getData/sensor/{sensorId}")
    public List<ZoneData> getLatestBySensor(@PathVariable String sensorId) {
        return zoneDataService.findLatestBySensor(sensorId);
    }


}
