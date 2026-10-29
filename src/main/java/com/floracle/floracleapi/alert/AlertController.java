package com.floracle.floracleapi.alert;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/alerts")
public class AlertController {

    private final AlertService alertService;
    private final AlertCheckJob checkJob;

    public AlertController(AlertService alertService, AlertCheckJob checkJob) {
        this.alertService = alertService;
        this.checkJob = checkJob;
    }

    /** all filters optional; userId limits the list to alerts for that user's vessels */
    @GetMapping
    public List<AlertDto> list(@RequestParam(required = false) UUID userId,
                               @RequestParam(required = false) UUID vesselId,
                               @RequestParam(required = false) Boolean resolved) {
        return alertService.list(userId, vesselId, resolved);
    }

    @GetMapping("/{id}")
    public AlertDto get(@PathVariable UUID id) {
        return alertService.get(id);
    }

    @PatchMapping("/{id}/resolve")
    public AlertDto resolve(@PathVariable UUID id) {
        return alertService.resolve(id);
    }

    /** Runs the alert check once */
    @PostMapping("/check")
    public Map<String, Integer> check() {
        return Map.of("alertsOpened", checkJob.checkAll());
    }

    /** Development only */
    @PostMapping("/evaluate")
    public List<AlertDto> evaluate(@RequestBody EvaluateRequest request) {
        List<ReadingSnapshot> readings = request.readings() == null ? List.of() : request.readings();
        return alertService.processVessel(request.vesselId(), request.ranges(), readings, Instant.now());
    }
}