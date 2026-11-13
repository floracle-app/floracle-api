package com.floracle.floracleapi.alert;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlertRuleEvaluatorTest {

    // Monstera deliciosa ranges from Open Plantbook (the values we saw when testing the lookup endpoint)
    private static final PlantRanges MONSTERA =
            new PlantRanges(15.0, 60.0, 800.0, 15000.0, 12.0, 32.0, 30.0, 85.0);

    private static ReadingSnapshot reading(Double moisture, Double lux, Double temp, Double humidity) {
        return new ReadingSnapshot(Instant.parse("2026-10-26T12:00:00Z"), moisture, lux, temp, humidity);
    }

    @Test
    void allInRangeRaisesNothing() {
        assertTrue(AlertRuleEvaluator.evaluate(MONSTERA, reading(40.0, 5000.0, 22.0, 50.0)).isEmpty());
    }

    @Test
    void impossibleValuesAreDetectedAndStripped() {
        ReadingSnapshot bad = reading(40.0, 5000.0, -127.0, 50.0);
        assertTrue(AlertRuleEvaluator.isInvalid(bad));
        assertTrue(AlertRuleEvaluator.isInvalid(reading(40.0, 5000.0, 85.0, 50.0)));
        assertFalse(AlertRuleEvaluator.isInvalid(reading(40.0, 5000.0, 22.0, 50.0)));
        ReadingSnapshot clean = AlertRuleEvaluator.sanitize(bad);
        assertNull(clean.tempC());
        assertEquals(40.0, clean.moisturePercent());
    }

    @Test
    void anImpossibleTemperatureDoesNotRaiseAColdAlert() {
        ReadingSnapshot bad = reading(40.0, 5000.0, -127.0, 50.0);
        assertTrue(AlertRuleEvaluator.evaluate(MONSTERA, AlertRuleEvaluator.sanitize(bad)).isEmpty());
    }

    @Test
    void sensorErrorNeedsTheConfiguredNumberOfBadReadingsInARow() {
        ReadingSnapshot bad = reading(40.0, null, -127.0, null);
        ReadingSnapshot ok = reading(40.0, null, 22.0, null);
        assertFalse(AlertRuleEvaluator.sensorError(List.of(bad), 2));
        assertFalse(AlertRuleEvaluator.sensorError(List.of(bad, ok), 2));
        assertTrue(AlertRuleEvaluator.sensorError(List.of(bad, bad), 2));
    }

    @Test
    void anOpenLowMoistureAlertHoldsUntilMoistureIsPastTheBuffer() {
        // Monstera moisture minimum is 15, so with the 3-point buffer it closes only above 18
        Set<AlertType> open = EnumSet.of(AlertType.LOW_MOISTURE);
        assertEquals(EnumSet.of(AlertType.LOW_MOISTURE),
                AlertRuleEvaluator.stillViolating(MONSTERA, reading(16.0, 5000.0, 22.0, 50.0), open));
        assertEquals(EnumSet.of(AlertType.LOW_MOISTURE),
                AlertRuleEvaluator.stillViolating(MONSTERA, reading(18.0, 5000.0, 22.0, 50.0), open));
        assertTrue(AlertRuleEvaluator.stillViolating(MONSTERA, reading(18.5, 5000.0, 22.0, 50.0), open).isEmpty());
    }

    @Test
    void theBufferOnlyAppliesToAlertsThatAreAlreadyOpen() {
        assertTrue(AlertRuleEvaluator.stillViolating(MONSTERA, reading(16.0, 5000.0, 22.0, 50.0),
                EnumSet.noneOf(AlertType.class)).isEmpty());
    }

    @Test
    void anOpenHighTemperatureAlertHoldsInsideTheBuffer() {
        // Monstera temperature maximum is 32, buffer is 1 degree
        Set<AlertType> open = EnumSet.of(AlertType.HIGH_TEMPERATURE);
        assertEquals(EnumSet.of(AlertType.HIGH_TEMPERATURE),
                AlertRuleEvaluator.stillViolating(MONSTERA, reading(40.0, 5000.0, 31.5, 50.0), open));
        assertTrue(AlertRuleEvaluator.stillViolating(MONSTERA, reading(40.0, 5000.0, 30.5, 50.0), open).isEmpty());
    }
    @Test
    void valueForSensorErrorIsTheImpossibleValue() {
        assertEquals(-127.0, AlertRuleEvaluator.valueFor(AlertType.SENSOR_ERROR, reading(40.0, null, -127.0, null)));
    }
    @Test
    void drasticTempDropNeedsFifteenDegreesFahrenheitFromTheWindowHigh() {
        double dropC = 15.0 * 5.0 / 9.0;
        assertTrue(AlertRuleEvaluator.drasticTempDrop(30.0, reading(40.0, null, 21.0, null), dropC));
        assertFalse(AlertRuleEvaluator.drasticTempDrop(30.0, reading(40.0, null, 23.0, null), dropC));
        assertFalse(AlertRuleEvaluator.drasticTempDrop(null, reading(40.0, null, 10.0, null), dropC));
        assertFalse(AlertRuleEvaluator.drasticTempDrop(30.0, reading(40.0, null, null, null), dropC));
    }

    @Test
    void valueForDrasticTempDropIsTheCurrentTemperature() {
        assertEquals(21.0, AlertRuleEvaluator.valueFor(AlertType.DRASTIC_TEMP_DROP, reading(40.0, null, 21.0, null)));
    }
    @Test
    void boundariesAreInRange() {
        assertTrue(AlertRuleEvaluator.evaluate(MONSTERA, reading(15.0, 800.0, 12.0, 30.0)).isEmpty());
        assertTrue(AlertRuleEvaluator.evaluate(MONSTERA, reading(60.0, 15000.0, 32.0, 85.0)).isEmpty());
    }

    @Test
    void dryAndHotAndDimRaiseTheMatchingAlerts() {
        Set<AlertType> got = AlertRuleEvaluator.evaluate(MONSTERA, reading(10.0, 300.0, 35.0, 50.0));
        assertEquals(EnumSet.of(AlertType.LOW_MOISTURE, AlertType.LOW_LIGHT, AlertType.HIGH_TEMPERATURE), got);
    }

    @Test
    void missingValuesAreNeverAlertedOn() {
        assertTrue(AlertRuleEvaluator.evaluate(MONSTERA, reading(null, null, null, null)).isEmpty());
        PlantRanges noData = new PlantRanges(null, null, null, null, null, null, null, null);
        assertTrue(AlertRuleEvaluator.evaluate(noData, reading(1.0, 1.0, 1.0, 1.0)).isEmpty());
    }

    @Test
    void statusReportsLowOkHighUnknown() {
        assertEquals(AlertRuleEvaluator.RangeStatus.LOW, AlertRuleEvaluator.status(5.0, 10.0, 20.0));
        assertEquals(AlertRuleEvaluator.RangeStatus.OK, AlertRuleEvaluator.status(15.0, 10.0, 20.0));
        assertEquals(AlertRuleEvaluator.RangeStatus.HIGH, AlertRuleEvaluator.status(25.0, 10.0, 20.0));
        assertEquals(AlertRuleEvaluator.RangeStatus.UNKNOWN, AlertRuleEvaluator.status(null, 10.0, 20.0));
        assertEquals(AlertRuleEvaluator.RangeStatus.UNKNOWN, AlertRuleEvaluator.status(5.0, null, null));
    }

    @Test
    void oneBadReadingIsNotConfirmedButTwoInARowAre() {
        ReadingSnapshot dry = reading(10.0, 5000.0, 22.0, 50.0);
        ReadingSnapshot ok = reading(40.0, 5000.0, 22.0, 50.0);

        assertTrue(AlertRuleEvaluator.confirmed(MONSTERA, List.of(dry), 2).isEmpty(), "only one reading so far");
        assertTrue(AlertRuleEvaluator.confirmed(MONSTERA, List.of(dry, ok), 2).isEmpty(), "older reading was fine");
        assertEquals(EnumSet.of(AlertType.LOW_MOISTURE),
                AlertRuleEvaluator.confirmed(MONSTERA, List.of(dry, dry), 2));
    }

    @Test
    void rapidDropNeedsAtLeastTheConfiguredFall() {
        // newest first: 30, 40, 55, 60 -> fell 30 points across the window
        List<ReadingSnapshot> falling = List.of(
                reading(30.0, null, null, null), reading(40.0, null, null, null),
                reading(55.0, null, null, null), reading(60.0, null, null, null));
        assertTrue(AlertRuleEvaluator.rapidMoistureDrop(falling, 4, 25.0));
        assertFalse(AlertRuleEvaluator.rapidMoistureDrop(falling, 4, 35.0));

        List<ReadingSnapshot> rising = List.of(reading(60.0, null, null, null), reading(30.0, null, null, null));
        assertFalse(AlertRuleEvaluator.rapidMoistureDrop(rising, 4, 25.0));
        assertFalse(AlertRuleEvaluator.rapidMoistureDrop(List.of(reading(30.0, null, null, null)), 4, 25.0));
    }

    @Test
    void valueForPicksTheRightReading() {
        ReadingSnapshot s = reading(10.0, 300.0, 35.0, 20.0);
        assertEquals(10.0, AlertRuleEvaluator.valueFor(AlertType.LOW_MOISTURE, s));
        assertEquals(300.0, AlertRuleEvaluator.valueFor(AlertType.LOW_LIGHT, s));
        assertEquals(35.0, AlertRuleEvaluator.valueFor(AlertType.HIGH_TEMPERATURE, s));
        assertEquals(20.0, AlertRuleEvaluator.valueFor(AlertType.LOW_HUMIDITY, s));
        assertNull(AlertRuleEvaluator.valueFor(AlertType.SENSOR_OFFLINE, s));
    }

    @Test
    void moistureCalibrationMapsRawToPercentAndClamps() {
        // dry air reads 3000, water reads 1200
        assertEquals(0.0, MoistureCalibration.toPercent(3000, 3000, 1200), 0.001);
        assertEquals(100.0, MoistureCalibration.toPercent(1200, 3000, 1200), 0.001);
        assertEquals(50.0, MoistureCalibration.toPercent(2100, 3000, 1200), 0.001);
        assertEquals(0.0, MoistureCalibration.toPercent(3500, 3000, 1200), 0.001);
        assertEquals(100.0, MoistureCalibration.toPercent(900, 3000, 1200), 0.001);
        assertNull(MoistureCalibration.toPercent(2100, 1200, 1200));
        assertNull(MoistureCalibration.toPercent(null, 3000, 1200));
    }
}
