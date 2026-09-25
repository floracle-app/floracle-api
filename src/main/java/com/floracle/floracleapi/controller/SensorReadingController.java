package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.dto.SensorReadingRequest;
import com.floracle.floracleapi.dto.SensorReadingResponse;
import com.floracle.floracleapi.service.SensorReadingService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/sensors/{sensorId}/readings")
public class SensorReadingController {

    private final SensorReadingService sensorReadingService;

    public SensorReadingController(SensorReadingService sensorReadingService) {
        this.sensorReadingService = sensorReadingService;
    }

    // Kathleen's Arduino posts here
    @PostMapping
    public ResponseEntity<SensorReadingResponse> receiveReading(
            @PathVariable Long sensorId,
            @RequestBody SensorReadingRequest request) {
        return ResponseEntity.ok(sensorReadingService.saveReading(sensorId, request));
    }

    // Muhammad's dashboard reads from here
    @GetMapping("/latest")
    public ResponseEntity<SensorReadingResponse> getLatestReading(@PathVariable Long sensorId) {
        return ResponseEntity.ok(sensorReadingService.getLatestReading(sensorId));
    }
}