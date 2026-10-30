package com.floracle.floracleapi.alert;

import java.time.Instant;
import java.util.UUID;

/** What the app receives for one alert, with its suggestion and the plant it is about attached. */
public record AlertDto(
        UUID id,
        UUID vesselId,
        String vesselLabel,
        String plantName,
        AlertType type,
        Severity severity,
        String message,
        Double triggeredValue,
        String suggestionTitle,
        String suggestionBody,
        Instant createdAt,
        Instant resolvedAt) {

    /** Without the vessel and plant names; use {@link AlertDtoMapper} when they are wanted. */
    public static AlertDto from(VesselAlert a) {
        return from(a, null, null);
    }

    public static AlertDto from(VesselAlert a, String vesselLabel, String plantName) {
        Suggestion s = a.getSuggestion();
        return new AlertDto(
                a.getId(), a.getVesselId(), vesselLabel, plantName,
                a.getType(), a.getSeverity(), a.getMessage(), a.getTriggeredValue(),
                s == null ? null : s.getTitle(),
                s == null ? null : s.getBody(),
                a.getCreatedAt(), a.getResolvedAt());
    }
}