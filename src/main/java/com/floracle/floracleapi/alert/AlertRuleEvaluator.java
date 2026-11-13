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

    // A soil probe can't really read outside these limits. A disconnected temperature probe
    // reports -127, and a freshly reset one reports 85.
    public static final double MIN_VALID_TEMP_C = -40.0;
    public static final double MAX_VALID_TEMP_C = 80.0;

    // How far past the limit a value must recover before an open alert closes (stops flickering).
    static final double MOISTURE_BUFFER = 3.0;        // percentage points
    static final double HUMIDITY_BUFFER = 3.0;        // percentage points
    static final double TEMP_BUFFER_C = 1.0;          // degrees C
    static final double LIGHT_BUFFER_FRACTION = 0.03; // 3% of the limit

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

    /**
     * Like {@link #evaluate}, but an alert that is already open is kept while the reading is still
     * inside the recovery buffer. Example: moisture alerts below 25, so it only closes above 28.
     */
    public static Set<AlertType> stillViolating(PlantRanges r, ReadingSnapshot s, Set<AlertType> open) {
        Set<AlertType> out = evaluate(r, s);
        if (r == null || s == null) {
            return out;
        }
        hold(out, open, AlertType.LOW_MOISTURE, s.moisturePercent(), r.moistureMin(), true, MOISTURE_BUFFER);
        hold(out, open, AlertType.HIGH_MOISTURE, s.moisturePercent(), r.moistureMax(), false, MOISTURE_BUFFER);
        hold(out, open, AlertType.LOW_LIGHT, s.lux(), r.lightMin(), true, buffer(r.lightMin()));
        hold(out, open, AlertType.HIGH_LIGHT, s.lux(), r.lightMax(), false, buffer(r.lightMax()));
        hold(out, open, AlertType.LOW_TEMPERATURE, s.tempC(), r.tempMin(), true, TEMP_BUFFER_C);
        hold(out, open, AlertType.HIGH_TEMPERATURE, s.tempC(), r.tempMax(), false, TEMP_BUFFER_C);
        hold(out, open, AlertType.LOW_HUMIDITY, s.humidityPercent(), r.humidityMin(), true, HUMIDITY_BUFFER);
        hold(out, open, AlertType.HIGH_HUMIDITY, s.humidityPercent(), r.humidityMax(), false, HUMIDITY_BUFFER);
        return out;
    }

    private static double buffer(Double limit) {
        return limit == null ? 0.0 : Math.abs(limit) * LIGHT_BUFFER_FRACTION;
    }

    private static void hold(Set<AlertType> out, Set<AlertType> open, AlertType type,
                             Double value, Double limit, boolean isLowLimit, double buffer) {
        if (!open.contains(type) || value == null || limit == null) {
            return;
        }
        boolean insideBuffer = isLowLimit ? value <= limit + buffer : value >= limit - buffer;
        if (insideBuffer) {
            out.add(type);
        }
    }

    private static boolean outside(Double v, double lo, double hi) {
        return v != null && (v < lo || v > hi);
    }

    /** True when any value in the reading is physically impossible. */
    public static boolean isInvalid(ReadingSnapshot s) {
        return s != null
                && (outside(s.moisturePercent(), 0, 100)
                || outside(s.tempC(), MIN_VALID_TEMP_C, MAX_VALID_TEMP_C)
                || outside(s.humidityPercent(), 0, 100)
                || (s.lux() != null && s.lux() < 0));
    }

    /** A copy of the reading with impossible values removed, so they can't raise range alerts. */
    public static ReadingSnapshot sanitize(ReadingSnapshot s) {
        if (s == null) {
            return null;
        }
        return new ReadingSnapshot(
                s.recordedAt(),
                outside(s.moisturePercent(), 0, 100) ? null : s.moisturePercent(),
                (s.lux() != null && s.lux() < 0) ? null : s.lux(),
                outside(s.tempC(), MIN_VALID_TEMP_C, MAX_VALID_TEMP_C) ? null : s.tempC(),
                outside(s.humidityPercent(), 0, 100) ? null : s.humidityPercent());
    }

    /** True when each of the newest {@code needed} readings has an impossible value. */
    public static boolean sensorError(List<ReadingSnapshot> latestFirst, int needed) {
        if (latestFirst == null || needed < 1 || latestFirst.size() < needed) {
            return false;
        }
        for (int i = 0; i < needed; i++) {
            if (!isInvalid(latestFirst.get(i))) {
                return false;
            }
        }
        return true;
    }

    /** True when the temperature fell at least {@code minDropC} from the highest reading in the window. */
    public static boolean drasticTempDrop(Double windowMaxTempC, ReadingSnapshot newest, double minDropC) {
        return windowMaxTempC != null
                && newest != null
                && newest.tempC() != null
                && (windowMaxTempC - newest.tempC()) >= minDropC;
    }

    private static Double invalidValue(ReadingSnapshot s) {
        if (outside(s.tempC(), MIN_VALID_TEMP_C, MAX_VALID_TEMP_C)) {
            return s.tempC();
        }
        if (outside(s.moisturePercent(), 0, 100)) {
            return s.moisturePercent();
        }
        if (outside(s.humidityPercent(), 0, 100)) {
            return s.humidityPercent();
        }
        return s.lux();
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
            case SENSOR_ERROR -> invalidValue(s);
            case DRASTIC_TEMP_DROP -> s.tempC();
        };
    }
}