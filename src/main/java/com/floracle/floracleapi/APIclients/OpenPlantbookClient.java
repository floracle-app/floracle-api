package com.floracle.floracleapi.APIclients;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Map;

@Component
public class OpenPlantbookClient {
    private static final String BASE = "https://open.plantbook.io/api/v1";
    private final RestClient rest = RestClient.create();
    private final String clientId;
    private final String clientSecret;
    private String token;
    private Instant tokenExpiry = Instant.EPOCH;

    public OpenPlantbookClient(@Value("${OPENPLANTBOOK_CLIENT_ID:}") String clientId,
                               @Value("${OPENPLANTBOOK_CLIENT_SECRET:}") String clientSecret) {
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    private synchronized String token() {
        if (token != null && Instant.now().isBefore(tokenExpiry)) return token;
        if (clientId.isBlank() || clientSecret.isBlank()) {
            throw new IllegalStateException("Open Plantbook credentials are not set");
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        Map<String, Object> res = rest.post()
                .uri(BASE + "/token/")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(new ParameterizedTypeReference<Map<String, Object>>() {});
        token = (String) res.get("access_token");
        int expiresIn = res.get("expires_in") instanceof Number n ? n.intValue() : 3600;
        tokenExpiry = Instant.now().plusSeconds(Math.max(60, expiresIn - 60));
        return token;
    }

    public Map<String, Object> search(String query) {
        return rest.get()
                .uri(BASE + "/plant/search?alias={q}", query)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token())
                .retrieve()
                .body(new ParameterizedTypeReference<Map<String, Object>>() {});
    }

    /** Returns null if the plant id does not exist. */
    public Map<String, Object> detail(String pid) {
        try {
            return rest.get()
                    .uri(BASE + "/plant/detail/{pid}/", pid)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token())
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {});
        } catch (HttpClientErrorException.NotFound e) {
            return null;
        }
    }
}