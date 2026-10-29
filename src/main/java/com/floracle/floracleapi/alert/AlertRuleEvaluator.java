package com.floracle.floracleapi.alert;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The alert rules, with no database or Spring in it - easy to test and to change.
 */
public final class AlertRuleEvaluator {

    /** Where a value sits compared with a plant's ideal range. */
    public enum RangeStatus { LOW, OK, HIGH, UNKNOWN }

    private AlertRuleEvaluator() {
    }

    /** Too low, fine, or too high. UNKNOWN when the value or both limits are missing. */
    public static RangeStatus status(Double value, Double min, Double max) {
        if (value == null || (min == null && max == null)) {
            return RangeStatus.UNKNOWN;
        }
        if (min != null && value < min) {
            return RangeStatus.LOW;
        }
        if (max != null && value > max) {
            return RangeStatus.HIGH;
        }
        return RangeStatus.OK;
    }

    /** Which range-based alerts this one reading would trigger. Does not include RAPID_MOISTURE_DROP or SENSOR_OFFLINE. */
    public static Set<AlertType> evaluate(PlantRanges r, ReadingSnapshot s) {
        Set<AlertType> out = EnumSet.noneOf(AlertType.class);
        if (r == null || s == null) {
            return out;
        }
        add(out, status(s.moisturePercent(), r.moistureMin(), r.moistureMax()), AlertType.LOW_MOISTURE, AlertType.HIGH_MOISTURE);
        add(out, status(s.lux(), r.lightMin(), r.lightMax()), AlertType.LOW_LIGHT, AlertType.HIGH_LIGHT);
        add(out, status(s.tempC(), r.tempMin(), r.tempMax()), AlertType.LOW_TEMPERATURE, AlertType.HIGH_TEMPERATURE);
        add(out, status(s.humidityPercent(), r.humidityMin(), r.humidityMax()), AlertType.LOW_HUMIDITY, AlertType.HIGH_HUMIDITY);
        return out;
    }

    private static void add(Set<AlertType> out, RangeStatus st, AlertType low, AlertType high) {
        if (st == RangeStatus.LOW) {
            out.add(low);
        } else if (st == RangeStatus.HIGH) {
            out.add(high);
        }
    }

    /**
     * Alerts that fired on EVERY one of the newest {@code needed} readings. One bad reading is not enough;
     * Returns nothing until there are {@code needed} readings.
     *
     * @param latestFirst readings, newest first
     */
    public static Set<AlertType> confirmed(PlantRanges r, List<ReadingSnapshot> latestFirst, int needed) {
        Set<AlertType> out = EnumSet.noneOf(AlertType.class);
        if (latestFirst == null || needed < 1 || latestFirst.size() < needed) {
            return out;
        }
        out.addAll(evaluate(r, latestFirst.get(0)));
        for (int i = 1; i < needed && !out.isEmpty(); i++) {
            out.retainAll(evaluate(r, latestFirst.get(i)));
        }
        return out;
    }

    /**
     * True when moisture fell by at least {@code minDropPoints} percentage points across the newest
     * {@code window} readings (a drastic curve, which can mean the pot is too small or drains too fast).
     * Needs at least two readings with a moisture value.
     *
     * @param latestFirst readings, newest first
     */
    public static boolean rapidMoistureDrop(List<ReadingSnapshot> latestFirst, int window, double minDropPoints) {
        if (latestFirst == null || window < 2) {
            return false;
        }
        Double newest = null;
        Double oldest = null;
        int used = 0;
        for (ReadingSnapshot s : latestFirst) {
            if (used >= window) {
                break;
            }
            used++;
            if (s.moisturePercent() == null) {
                continue;
            }
            if (newest == null) {
                newest = s.moisturePercent();
            }
            oldest = s.moisturePercent();
        }
        return newest != null && oldest != null && !newest.equals(oldest) && (oldest - newest) >= minDropPoints;
    }

    /** The reading value an alert type is about, stored with the alert for display. */
    public static Double valueFor(AlertType type, ReadingSnapshot s) {
        if (s == null) {
            return null;
        }
        return switch (type) {
            case LOW_MOISTURE, HIGH_MOISTURE, RAPID_MOISTURE_DROP -> s.moisturePercent();
            case LOW_LIGHT, HIGH_LIGHT -> s.lux();
            case LOW_TEMPERATURE, HIGH_TEMPERATURE -> s.tempC();
            case LOW_HUMIDITY, HIGH_HUMIDITY -> s.humidityPercent();
            case SENSOR_OFFLINE -> null;
        };
    }
}
