package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.APIclients.PlantNetClient;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;

@RestController
@RequestMapping("/api/plants")
public class PlantIdentifyController {

    private final PlantNetClient plantNet;

    public PlantIdentifyController(PlantNetClient plantNet) {
        this.plantNet = plantNet;
    }

    @PostMapping("/identify")
    @SuppressWarnings("unchecked")
    public ResponseEntity<?> identify(@RequestParam("image") MultipartFile image) {
        if (image.isEmpty()) return ResponseEntity.badRequest().body(Map.of("error", "No image"));
        try {
            Map<String, Object> raw = plantNet.identify(image);
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> r : (List<Map<String, Object>>) raw.getOrDefault("results", List.of())) {
                Map<String, Object> species = (Map<String, Object>) r.get("species");
                out.add(Map.of(
                    "scientificName", species.get("scientificNameWithoutAuthor"),
                    "commonNames", species.getOrDefault("commonNames", List.of()),
                    "score", r.get("score")));
            }
            if (out.isEmpty()) return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "No match"));
            return ResponseEntity.ok(Map.of("results", out));
        } catch (HttpClientErrorException.NotFound e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "No match"));
        } catch (HttpClientErrorException.TooManyRequests e) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of("error", "Daily limit reached"));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("error", "Identify failed"));
        }
    }
}