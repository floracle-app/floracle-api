package com.floracle.floracleapi.alert;

import com.floracle.floracleapi.exception.ResourceNotFound;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/**
 * Turns "alert not found" into a 404 instead of a server error. It only applies to the
 * alerts controller, so no other endpoint changes behavior.
 */
@RestControllerAdvice(assignableTypes = AlertController.class)
public class AlertExceptionHandler {

    @ExceptionHandler(ResourceNotFound.class)
    public ResponseEntity<Map<String, String>> notFound(ResourceNotFound e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
    }
}