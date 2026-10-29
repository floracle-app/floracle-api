package com.floracle.floracleapi.alert;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlertDeciderTest {

    @Test
    void newConfirmedAlertIsCreated() {
        var d = AlertDecider.decide(EnumSet.of(AlertType.LOW_MOISTURE),
                EnumSet.of(AlertType.LOW_MOISTURE), EnumSet.noneOf(AlertType.class));
        assertEquals(EnumSet.of(AlertType.LOW_MOISTURE), d.toCreate());
        assertTrue(d.toResolve().isEmpty());
    }

    @Test
    void alreadyOpenAlertIsNotCreatedAgain() {
        var d = AlertDecider.decide(EnumSet.of(AlertType.LOW_MOISTURE),
                EnumSet.of(AlertType.LOW_MOISTURE), EnumSet.of(AlertType.LOW_MOISTURE));
        assertTrue(d.toCreate().isEmpty());
        assertTrue(d.toResolve().isEmpty());
    }

    @Test
    void openAlertIsResolvedOnceTheConditionClears() {
        var d = AlertDecider.decide(EnumSet.noneOf(AlertType.class),
                EnumSet.noneOf(AlertType.class), EnumSet.of(AlertType.LOW_MOISTURE, AlertType.HIGH_TEMPERATURE));
        assertTrue(d.toCreate().isEmpty());
        assertEquals(EnumSet.of(AlertType.LOW_MOISTURE, AlertType.HIGH_TEMPERATURE), d.toResolve());
    }

    @Test
    void anAlertThatIsViolatedButNotYetConfirmedStaysOpenAndIsNotDuplicated() {
        // moisture alert is open; newest reading still dry but the "confirmed" window is shorter now
        var d = AlertDecider.decide(EnumSet.noneOf(AlertType.class),
                EnumSet.of(AlertType.LOW_MOISTURE), EnumSet.of(AlertType.LOW_MOISTURE));
        assertTrue(d.toCreate().isEmpty());
        assertTrue(d.toResolve().isEmpty());
    }
}

