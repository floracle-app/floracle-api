package com.floracle.floracleapi.alert;

public final class MoistureCalibration {

    private MoistureCalibration() {
    }

    /**
     * @param raw      raw sensor reading
     * @param dryValue raw reading with the sensor in dry air (0 percent)
     * @param wetValue raw reading with the sensor in water (100 percent)
     * @return moisture from 0 to 100, or null if the calibration values are unusable
     */
    public static Double toPercent(Integer raw, Integer dryValue, Integer wetValue) {
        if (raw == null || dryValue == null || wetValue == null || dryValue.equals(wetValue)) {
            return null;
        }
        double pct = (dryValue - raw) * 100.0 / (dryValue - wetValue);
        return Math.max(0.0, Math.min(100.0, pct));
    }
}
