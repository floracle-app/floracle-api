package com.floracle.floracleapi.alert;

import com.floracle.floracleapi.push.AlertPushNotifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Runs the alert check for every active vessel on a timer, and on demand
 */
@Component
public class AlertCheckJob {

    private static final Logger log = LoggerFactory.getLogger(AlertCheckJob.class);

    private final AlertService alertService;
    private final Optional<VesselAlertInputs> inputs;
    private final AlertPushNotifier pushNotifier;
    private boolean warnedNoInputs = false;

    public AlertCheckJob(AlertService alertService,
                         Optional<VesselAlertInputs> inputs,
                         AlertPushNotifier pushNotifier) {
        this.alertService = alertService;
        this.inputs = inputs;
        this.pushNotifier = pushNotifier;
    }

    @Scheduled(
            fixedDelayString = "${floracle.alerts.check-interval-ms:300000}",
            initialDelayString = "${floracle.alerts.initial-delay-ms:60000}")
    public void scheduledRun() {
        checkAll();
    }

    /** @return how many new alerts were opened */
    public int checkAll() {
        if (inputs.isEmpty()) {
            if (!warnedNoInputs) {
                log.warn("Alert check skipped: no VesselAlertInputs bean yet (see VesselAlertInputs)");
                warnedNoInputs = true;
            }
            return 0;
        }
        VesselAlertInputs in = inputs.get();
        int opened = 0;
        Instant now = Instant.now();
        for (UUID vesselId : in.activeVesselIds()) {
            try {
                // Users who turned notifications off get no alerts
                if (!in.notificationsEnabled(vesselId)) {
                    continue;
                }
                Optional<PlantRanges> ranges = in.rangesFor(vesselId);
                if (ranges.isEmpty()) {
                    continue; // no plant on this vessel yet
                }
                List<ReadingSnapshot> readings = in.latestReadings(vesselId, AlertService.DROP_WINDOW);
                Double windowMax = in.maxTemperatureSince(vesselId, now.minus(AlertService.DRASTIC_TEMP_WINDOW))
                        .orElse(null);

                List<AlertDto> newlyOpened =
                        alertService.processVessel(vesselId, ranges.get(), readings, now, windowMax);
                opened += newlyOpened.size();

                // Push to the owner, skipping repeats of the same type within the cooldown.
                // A push problem must not stop the check or hide the count.
                try {
                    List<AlertDto> toPush = alertService.notifiable(newlyOpened, now);
                    pushNotifier.notifyOpened(vesselId, toPush.stream().map(AlertDto::message).toList());
                } catch (RuntimeException e) {
                    log.warn("Push notification failed for vessel {}", vesselId, e);
                }
            } catch (RuntimeException e) {
                // One bad vessel must not stop the check for the others
                log.error("Alert check failed for vessel {}", vesselId, e);
            }
        }
        return opened;
    }
}