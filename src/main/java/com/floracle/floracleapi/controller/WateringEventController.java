package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.dto.WateringEventDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.service.WateringEventService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/vessels")
public class WateringEventController {

    private final WateringEventService service;

    public WateringEventController(WateringEventService service) {
        this.service = service;
    }

    /** The person watered this plant now. */
    @PostMapping("/{id}/watered")
    public ResponseEntity<WateringEventDto> markWatered(@PathVariable UUID id) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(service.log(id));
        } catch (ResourceNotFound e) {
            return ResponseEntity.notFound().build();
        }
    }

    /** Logged waterings for the last N days, oldest first. */
    @GetMapping("/{id}/waterings")
    public ResponseEntity<List<WateringEventDto>> waterings(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "7") int days) {
        try {
            return ResponseEntity.ok(service.list(id, days));
        } catch (ResourceNotFound e) {
            return ResponseEntity.notFound().build();
        }
    }
}
