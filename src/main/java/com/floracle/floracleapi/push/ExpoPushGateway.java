package com.floracle.floracleapi.push;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Component
public class ExpoPushGateway implements PushGateway {

    private static final Logger log = LoggerFactory.getLogger(ExpoPushGateway.class);

    private final RestClient client = RestClient.builder().baseUrl("https://exp.host").build();

    @Override
    public void send(String token, String title, String body) {
        try {
            client.post()
                    .uri("/--/api/v2/push/send")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("to", token, "title", title, "body", body, "sound", "default"))
                    .retrieve()
                    .toBodilessEntity();
            log.info("Push sent: {}", title);
        } catch (RuntimeException e) {
            // A failed push must never break the alert check.
            log.warn("Push failed: {}", e.getMessage());
        }
    }
}