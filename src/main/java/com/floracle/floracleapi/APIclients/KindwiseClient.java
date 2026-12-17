package com.floracle.floracleapi.APIclients;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Talks to Kindwise (plant.id) for plant health checks.
 *
 * Two calls:
 *  - remainingCredits(): free, asks how many credits we have left.
 *  - healthAssessment(): costs 1 credit per call.
 *
 * Never retries. RestClient does not retry on its own, and nothing here loops, because a
 * second attempt would spend a second credit.
 *
 * The API key is read from KINDWISE_API_KEY, falling back to the legacy kindwise.api-key
 * (Docker Compose env files reject dotted names). It is only ever put in the
 * Api-Key request header. Never log it or put it in an error message.
 */
@Component
public class KindwiseClient {

    static final String BASE_URL = "https://plant.id/api/v3";
    static final String HEALTH_DETAILS = "local_name,description,treatment,url,is_harmful";

    private final RestClient rest;
    private final String apiKey;

    @Autowired
    public KindwiseClient(@Value("${KINDWISE_API_KEY:${kindwise.api-key:}}") String apiKey) {
        this(apiKey, RestClient.builder().requestFactory(timeouts()));
    }

    /** Lets tests plug in a fake Kindwise server. */
    KindwiseClient(String apiKey, RestClient.Builder builder) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.rest = builder.baseUrl(BASE_URL).build();
    }

    private static SimpleClientHttpRequestFactory timeouts() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(15));
        return factory;
    }

    /**
     * How many credits are left (remaining.total from usage_info). Free.
     * Throws if Kindwise can't be reached, answers with an error, or the number is missing.
     */
    public int remainingCredits() {
        requireKey();
        JsonNode usage = rest.get()
                .uri("/usage_info")
                .header("Api-Key", apiKey)
                .retrieve()
                .body(JsonNode.class);
        JsonNode total = usage == null ? null : usage.path("remaining").path("total");
        if (total == null || !total.isNumber()) {
            throw new IllegalStateException("usage_info had no remaining.total");
        }
        return total.asInt();
    }

    /**
     * Sends one photo for a health check. Costs 1 credit.
     * Never throws for an HTTP error status: it hands back the status so the caller decides.
     * Timeouts and connection failures do throw (ResourceAccessException).
     */
    public Response healthAssessment(byte[] photo) {
        requireKey();
        String base64 = Base64.getEncoder().encodeToString(photo); // plain base64, no "data:" prefix
        return rest.post()
                .uri(uri -> uri.path("/health_assessment").queryParam("details", HEALTH_DETAILS).build())
                .header("Api-Key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("images", List.of(base64)))
                .exchange((request, response) -> {
                    int status = response.getStatusCode().value();
                    // Only read the body on success; error text from Kindwise is never passed on.
                    JsonNode body = status >= 200 && status < 300 ? response.bodyTo(JsonNode.class) : null;
                    return new Response(status, body);
                });
    }

    private void requireKey() {
        if (apiKey.isEmpty()) throw new IllegalStateException("KINDWISE_API_KEY is not set");
    }

    /** What Kindwise answered: the HTTP status, and the JSON body when it was a success. */
    public record Response(int status, JsonNode body) {
        public boolean ok() {
            return status >= 200 && status < 300;
        }
    }
}
