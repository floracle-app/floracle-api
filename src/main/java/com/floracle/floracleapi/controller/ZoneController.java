package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.dto.ZoneDataDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.repository.UserRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import com.floracle.floracleapi.service.ZoneDataService;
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
    private final UserRepository userRepository;

   
    public record CreateZoneRequest(UUID userId, String name) {}

    @Autowired
    public ZoneController(ZoneDataService zoneDataService, ZoneRepository zoneRepository, UserRepository userRepository) {
        this.zoneDataService = zoneDataService;
        this.zoneRepository = zoneRepository;
        this.userRepository = userRepository;
    }

    //I added this endpoint to create a zone for a user.
    @PostMapping("/create")
    public ResponseEntity<Zone> createZone(@RequestBody CreateZoneRequest req) {
        if (req.userId() == null || req.name() == null || req.name().isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        User user = userRepository.findById(req.userId).orElseThrow(()-> new ResourceNotFound("user not found"));
        Zone saved = zoneRepository.save(
                Zone.builder()
                        .user(user)
                        .name(req.name().trim())
                        .build());
        return ResponseEntity.ok(saved);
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
    public List<ZoneData> getDataBySensor(@PathVariable String sensorId) {
        return zoneDataService.findBySensor(sensorId);
    }

}
