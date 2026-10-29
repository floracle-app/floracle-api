package com.floracle.floracleapi.APIclients;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@Component
public class PlantNetClient {

    private static final String URL = "https://my-api.plantnet.org/v2/identify/all";
    private final RestClient rest = RestClient.create();

    @Value("${PLANTNET_API_KEY:}")
    private String apiKey;

    @SuppressWarnings("unchecked")
    public Map<String, Object> identify(MultipartFile image) throws IOException {
        if (apiKey.isBlank()) throw new IllegalStateException("PLANTNET_API_KEY is not set");

        // PlantNet only accepts JPG or PNG; the filename tells Spring which content type to use
        String filename = "image/png".equals(image.getContentType()) ? "plant.png" : "plant.jpg";
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("images", new ByteArrayResource(image.getBytes()) {
            @Override public String getFilename() { return filename; }
        });
        body.add("organs", "auto");

        return rest.post()
                .uri(URL + "?api-key={k}&nb-results=3&lang=en", apiKey)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .retrieve()
                .body(Map.class);
    }
}