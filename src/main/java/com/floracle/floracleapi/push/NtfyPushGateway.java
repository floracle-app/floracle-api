package com.floracle.floracleapi.push;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@Primary
public class NtfyPushGateway implements PushGateway {
    private static final Logger log = LoggerFactory.getLogger(NtfyPushGateway.class);

    private final ExpoPushGateway expo;
    private final String topic;
    private final RestClient client = RestClient.create();

    public NtfyPushGateway(ExpoPushGateway expo, @Value("${ntfy.topic:}") String topic) {
        this.expo = expo;
        this.topic = topic;
    }

    @Override
    public void send(String token, String title, String body) {
        expo.send(token, title, body);
        if (topic == null || topic.isBlank()) {
            return;
        }
        try {
            client.post()
                    .uri("https://ntfy.sh/" + topic)
                    .header("Title", title)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            log.info("ntfy sent to topic {}", topic);
        } catch (Exception e) {
            log.warn("ntfy failed: {}", e.getMessage());
        }
    }
}