package com.floracle.floracleapi.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

import java.time.Duration;

/**
 * Verifies Supabase Auth access tokens against Supabase's /auth/v1/user endpoint so OAuth logins
 * (e.g. Google via Supabase Auth) cannot be spoofed with an unverified client payload.
 */
@Service
public class SupabaseAuthService {

    public record SupabaseIdentity(String email, String firstName, String lastName) {}

    private final RestClient rest;
    private final String supabaseUrl;
    private final String anonKey;

    // Public Supabase project URL & publishable key defaults (overridable via env or application properties).
    static final String DEFAULT_SUPABASE_URL = "https://ikuubgqqgikpsmyvpalg.supabase.co";
    static final String DEFAULT_PUBLISHABLE_KEY = "sb_publishable_wPaGkXe8FgjJ9vR_TMlddg_F2Gr--k4";

    @Autowired
    public SupabaseAuthService(
            @Value("${supabase.url:}") String configuredUrl,
            @Value("${supabase.anon-key:}") String configuredAnonKey,
            @Value("${spring.datasource.username:}") String dbUsername,
            @Value("${spring.datasource.url:}") String dbUrl) {
        this(resolveUrl(configuredUrl, dbUsername, dbUrl), resolveAnonKey(configuredAnonKey),
                RestClient.builder().requestFactory(timeouts()));
    }

    public SupabaseAuthService(String supabaseUrl, String anonKey, RestClient.Builder builder) {
        this.supabaseUrl = supabaseUrl == null ? "" : supabaseUrl.trim().replaceAll("/+$", "");
        this.anonKey = anonKey == null ? "" : anonKey.trim();
        this.rest = builder.build();
    }

    /** Exchanges a Supabase Auth user JWT for verified identity metadata. */
    public SupabaseIdentity verifyAccessToken(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing OAuth access token.");
        }
        if (supabaseUrl.isBlank() || anonKey.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Supabase OAuth is not configured on the server (set SUPABASE_ANON_KEY).");
        }

        JsonNode userNode;
        try {
            userNode = rest.get()
                    .uri(supabaseUrl + "/auth/v1/user")
                    .header("Authorization", "Bearer " + accessToken.trim())
                    .header("apikey", anonKey)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 401 || ex.getStatusCode().value() == 403) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired Google session.");
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not verify Supabase session.");
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not reach Supabase Auth.");
        }

        if (userNode == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Supabase session.");
        }
        String email = text(userNode, "email").toLowerCase();
        if (email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Google account did not return an email.");
        }

        JsonNode meta = userNode.path("user_metadata");
        String first = text(meta, "given_name");
        String last = text(meta, "family_name");
        if (first.isBlank() && last.isBlank()) {
            String full = text(meta, "full_name");
            if (full.isBlank()) full = text(meta, "name");
            if (!full.isBlank()) {
                String[] parts = full.trim().split("\\s+", 2);
                first = parts[0];
                last = parts.length > 1 ? parts[1] : "";
            }
        }
        if (first.isBlank()) first = email.split("@", 2)[0];
        if (last.isBlank()) last = "Grower";
        return new SupabaseIdentity(email, first, last);
    }

    public static String resolveUrl(String configuredUrl, String dbUsername, String dbUrl) {
        if (configuredUrl != null && !configuredUrl.isBlank()) return configuredUrl;
        String envUrl = System.getenv("SUPABASE_URL");
        if (envUrl != null && !envUrl.isBlank()) return envUrl;
        String publicUrl = System.getenv("EXPO_PUBLIC_SUPABASE_URL");
        if (publicUrl != null && !publicUrl.isBlank()) return publicUrl;
        String effectiveUser = dbUsername;
        if ((effectiveUser == null || effectiveUser.isBlank()) && dbUrl != null) {
            int idx = dbUrl.indexOf("user=");
            if (idx >= 0) {
                String tail = dbUrl.substring(idx + 5);
                int amp = tail.indexOf('&');
                effectiveUser = amp >= 0 ? tail.substring(0, amp) : tail;
            }
        }
        if (effectiveUser != null && effectiveUser.startsWith("postgres.")) {
            String ref = effectiveUser.substring("postgres.".length()).trim();
            if (!ref.isBlank()) return "https://" + ref + ".supabase.co";
        }
        return DEFAULT_SUPABASE_URL;
    }

    public static String resolveAnonKey(String configuredAnonKey) {
        if (configuredAnonKey != null && !configuredAnonKey.isBlank()) return configuredAnonKey;
        String envKey = System.getenv("SUPABASE_ANON_KEY");
        if (envKey != null && !envKey.isBlank()) return envKey;
        String publicKey = System.getenv("EXPO_PUBLIC_SUPABASE_ANON_KEY");
        if (publicKey != null && !publicKey.isBlank()) return publicKey;
        return DEFAULT_PUBLISHABLE_KEY;
    }

    private static String text(JsonNode node, String field) {
        JsonNode val = node.path(field);
        return val.isMissingNode() || val.isNull() ? "" : val.asText("").trim();
    }

    private static SimpleClientHttpRequestFactory timeouts() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(8));
        f.setReadTimeout(Duration.ofSeconds(12));
        return f;
    }
}
