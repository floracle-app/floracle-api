package com.floracle.floracleapi.alert;

public enum AlertType {
    LOW_MOISTURE("Soil is too dry", Severity.HIGH),
    HIGH_MOISTURE("Soil is too wet", Severity.MEDIUM),
    RAPID_MOISTURE_DROP("Soil moisture is dropping unusually fast", Severity.MEDIUM),
    LOW_LIGHT("Not enough light", Severity.MEDIUM),
    HIGH_LIGHT("Too much light", Severity.MEDIUM),
    LOW_TEMPERATURE("Air is too cold", Severity.HIGH),
    HIGH_TEMPERATURE("Air is too hot", Severity.HIGH),
    LOW_HUMIDITY("Air is too dry", Severity.LOW),
    HIGH_HUMIDITY("Air is too humid", Severity.LOW),
    SENSOR_OFFLINE("No readings received recently", Severity.MEDIUM),
    SENSOR_ERROR("Sensor reading looks wrong", Severity.MEDIUM),
    DRASTIC_TEMP_DROP("Temperature dropped suddenly", Severity.HIGH);

    private final String defaultMessage;
    private final Severity severity;

    AlertType(String defaultMessage, Severity severity) {
        this.defaultMessage = defaultMessage;
        this.severity = severity;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }

    public Severity getSeverity() {
        return severity;
    }
}
