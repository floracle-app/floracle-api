package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.service.AdvisorService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

/**
 * REST endpoints exposing Plant Health & Disease Diagnostics (sensor telemetry ML,
 * reaction analysis, leaf photo classification, and symptom synthesis).
 */
@RestController
@RequestMapping("/api/advisor")
public class AdvisorController {

    private final AdvisorService advisorService;

    public AdvisorController(AdvisorService advisorService) {
        this.advisorService = advisorService;
    }

    public record DiagnoseRequest(String observation, String imageBase64) {}

    /** Automatic disease & stress screening using live vessel/zone telemetry only. */
    @GetMapping("/vessel/{vesselId}/health-check")
    public ResponseEntity<Map<String, Object>> healthCheck(@PathVariable UUID vesselId) {
        return ResponseEntity.ok(advisorService.diagnoseVessel(vesselId, "", null));
    }

    /** Multimodal diagnosis combining live telemetry, user symptom notes, and optional base64 photo. */
    @PostMapping("/vessel/{vesselId}/diagnose")
    public ResponseEntity<Map<String, Object>> diagnose(
            @PathVariable UUID vesselId,
            @RequestBody(required = false) DiagnoseRequest req) {
        String obs = req != null ? req.observation() : "";
        String img = req != null ? req.imageBase64() : null;
        return ResponseEntity.ok(advisorService.diagnoseVessel(vesselId, obs, img));
    }

    /** Multipart leaf photo upload + telemetry disease check (mirrors /api/plants/identify upload flow). */
    @PostMapping("/vessel/{vesselId}/diagnose-image")
    public ResponseEntity<Map<String, Object>> diagnoseWithImage(
            @PathVariable UUID vesselId,
            @RequestParam("image") MultipartFile image,
            @RequestParam(value = "observation", required = false, defaultValue = "") String observation)
            throws IOException {
        if (image.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "No image uploaded"));
        }
        String b64 = Base64.getEncoder().encodeToString(image.getBytes());
        return ResponseEntity.ok(advisorService.diagnoseVessel(vesselId, observation, b64));
    }
}
