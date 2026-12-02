package com.floracle.floracleapi.health;

import org.springframework.http.HttpStatus;

/**
 * A health check that ended in a known error. Carries the status code and the short error
 * code the app sees, e.g. 429 + "OUT_OF_CREDITS". Never carries Kindwise's own error text.
 */
public class HealthCheckException extends RuntimeException {

    public static final String BAD_IMAGE = "BAD_IMAGE";
    public static final String OUT_OF_CREDITS = "OUT_OF_CREDITS";
    public static final String LIMIT_REACHED = "LIMIT_REACHED";
    public static final String HEALTH_SERVICE_UNAVAILABLE = "HEALTH_SERVICE_UNAVAILABLE";

    private final HttpStatus status;
    private final String code;

    public HealthCheckException(HttpStatus status, String code) {
        super(code);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
