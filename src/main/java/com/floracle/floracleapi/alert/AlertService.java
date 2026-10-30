package com.floracle.floracleapi.alert;

import com.floracle.floracleapi.exception.ResourceNotFound;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Reads, creates and resolves alerts. The rules themselves live in {@link AlertRuleEvaluator} and
 * {@link AlertDecider}; this class only loads data, applies their decision and saves.
 */
@Service
public class AlertService {

    // Tuning knobs. Start here when the thresholds need changing (later they can move to settings).
    static final int CONFIRM_READINGS = 2;            // out of range this many readings in a row before alerting
    static final int DROP_WINDOW = 4;                 // readings looked at for a rapid moisture drop
    static final double DROP_POINTS = 25.0;           // percentage points of moisture lost across that window
    static final Duration OFFLINE_AFTER = Duration.ofHours(6); // no reading for this long = sensor offline

    private final VesselAlertRepository alerts;
    private final SuggestionRepository suggestions;
    private final UserVesselLookup userVessels;
    private final AlertDtoMapper mapper;

    public AlertService(VesselAlertRepository alerts,
                        SuggestionRepository suggestions,
                        UserVesselLookup userVessels,
                        AlertDtoMapper mapper) {
        this.alerts = alerts;
        this.suggestions = suggestions;
        this.userVessels = userVessels;
        this.mapper = mapper;
    }

    // ------------------------------------------------------------------ reading

    /** All alerts, optionally for one vessel and/or only open or resolved ones. */
    @Transactional(readOnly = true)
    public List<AlertDto> list(UUID vesselId, Boolean resolved) {
        return list(null, vesselId, resolved);
    }

    /** Same as above, and when {@code userId} is given, only alerts for vessels that user owns. */
    @Transactional(readOnly = true)
    public List<AlertDto> list(UUID userId, UUID vesselId, Boolean resolved) {
        List<VesselAlert> found;
        if (vesselId == null) {
            found = resolved == null ? alerts.findAllByOrderByCreatedAtDesc()
                    : resolved ? alerts.findByResolvedAtIsNotNullOrderByCreatedAtDesc()
                    : alerts.findByResolvedAtIsNullOrderByCreatedAtDesc();
        } else {
            found = resolved == null ? alerts.findByVesselIdOrderByCreatedAtDesc(vesselId)
                    : resolved ? alerts.findByVesselIdAndResolvedAtIsNotNullOrderByCreatedAtDesc(vesselId)
                    : alerts.findByVesselIdAndResolvedAtIsNullOrderByCreatedAtDesc(vesselId);
        }
        if (userId != null) {
            Set<UUID> mine = userVessels.vesselIdsFor(userId);
            found = found.stream().filter(a -> mine.contains(a.getVesselId())).toList();
        }
        return mapper.toDtos(found);
    }

    @Transactional(readOnly = true)
    public AlertDto get(UUID id) {
        return mapper.toDto(find(id));
    }

    /** The user marks an alert as handled. */
    @Transactional
    public AlertDto resolve(UUID id) {
        VesselAlert a = find(id);
        if (a.isOpen()) {
            a.setResolvedAt(Instant.now());
            alerts.save(a);
        }
        return mapper.toDto(a);
    }

    private VesselAlert find(UUID id) {
        return alerts.findById(id).orElseThrow(() -> new ResourceNotFound("Alert not found"));
    }

    // ------------------------------------------------------------------ evaluating

    /**
     * Checks one vessel's latest readings against its plant's ranges, opens new alerts and closes
     * the ones that cleared.
     *
     * @param latestFirst readings in real units, newest first
     * @return the alerts that were newly opened by this call
     */
    @Transactional
    public List<AlertDto> processVessel(UUID vesselId, PlantRanges ranges, List<ReadingSnapshot> latestFirst, Instant now) {
        List<VesselAlert> openAlerts = alerts.findByVesselIdAndResolvedAtIsNull(vesselId);
        Set<AlertType> open = EnumSet.noneOf(AlertType.class);
        openAlerts.forEach(a -> open.add(a.getType()));

        ReadingSnapshot newest = latestFirst.isEmpty() ? null : latestFirst.get(0);
        Set<AlertType> confirmed;
        Set<AlertType> stillViolating;

        if (isOffline(newest, now)) {
            // No fresh data: raise SENSOR_OFFLINE and leave every other open alert as it is.
            confirmed = EnumSet.of(AlertType.SENSOR_OFFLINE);
            stillViolating = EnumSet.copyOf(open);
            stillViolating.add(AlertType.SENSOR_OFFLINE);
        } else {
            confirmed = AlertRuleEvaluator.confirmed(ranges, latestFirst, CONFIRM_READINGS);
            stillViolating = AlertRuleEvaluator.evaluate(ranges, newest);
            if (AlertRuleEvaluator.rapidMoistureDrop(latestFirst, DROP_WINDOW, DROP_POINTS)) {
                confirmed.add(AlertType.RAPID_MOISTURE_DROP);
                stillViolating.add(AlertType.RAPID_MOISTURE_DROP);
            }
        }

        AlertDecider.Decision decision = AlertDecider.decide(confirmed, stillViolating, open);

        List<VesselAlert> created = new ArrayList<>();
        for (AlertType type : decision.toCreate()) {
            VesselAlert a = new VesselAlert();
            a.setVesselId(vesselId);
            a.setType(type);
            a.setSeverity(type.getSeverity());
            a.setMessage(type.getDefaultMessage());
            a.setTriggeredValue(AlertRuleEvaluator.valueFor(type, newest));
            a.setSuggestion(suggestions.findFirstByAlertTypeAndActiveTrueOrderByPriorityAsc(type).orElse(null));
            created.add(alerts.save(a));
        }
        for (VesselAlert a : openAlerts) {
            if (decision.toResolve().contains(a.getType())) {
                a.setResolvedAt(now);
                alerts.save(a);
            }
        }
        return mapper.toDtos(created);
    }

    private static boolean isOffline(ReadingSnapshot newest, Instant now) {
        if (newest == null) {
            return true;
        }
        return newest.recordedAt() != null && Duration.between(newest.recordedAt(), now).compareTo(OFFLINE_AFTER) > 0;
    }
}