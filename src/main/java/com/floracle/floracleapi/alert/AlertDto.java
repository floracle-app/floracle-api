package com.floracle.floracleapi.alert;

import java.time.Instant;
import java.util.UUID;

/** What the app receives for one alert, with its suggestion already attached. */
public record AlertDto(
        UUID id,
        UUID vesselId,
        AlertType type,
        Severity severity,
        String message,
        Double triggeredValue,
        String suggestionTitle,
        String suggestionBody,
        Instant createdAt,
        Instant resolvedAt) {

    public static AlertDto from(VesselAlert a) {
        Suggestion s = a.getSuggestion();
        return new AlertDto(
                a.getId(), a.getVesselId(), a.getType(), a.getSeverity(), a.getMessage(), a.getTriggeredValue(),
                s == null ? null : s.getTitle(),
                s == null ? null : s.getBody(),
                a.getCreatedAt(), a.getResolvedAt());
    }
}
