package com.floracle.floracleapi.alert;


import java.util.EnumSet;
import java.util.Set;

/**
 * Decides which alerts to open and which to close, without touching the database
 */
public final class AlertDecider {

    public record Decision(Set<AlertType> toCreate, Set<AlertType> toResolve) {
    }

    private AlertDecider() {
    }

    /**
     * @param confirmed      alert types that are confirmed right now
     * @param stillViolating alert types whose condition holds in the newest reading
     * @param open           alert types already open (unresolved) for this vessel
     */
    public static Decision decide(Set<AlertType> confirmed, Set<AlertType> stillViolating, Set<AlertType> open) {
        Set<AlertType> create = EnumSet.noneOf(AlertType.class);
        create.addAll(confirmed);
        create.removeAll(open);

        Set<AlertType> resolve = EnumSet.noneOf(AlertType.class);
        resolve.addAll(open);
        resolve.removeAll(stillViolating);

        return new Decision(create, resolve);
    }
}
