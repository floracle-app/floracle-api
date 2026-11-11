package com.floracle.floracleapi.APIclients;

import com.floracle.floracleapi.dto.OpenMeteoForecastResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@Slf4j
public class OpenMeteoForecastClient {
    private final RestClient forecastClient = RestClient.create("https://api.open-meteo.com");

    public OpenMeteoForecastResponse fetchCurrent(double latitude, double longitude) {
        OpenMeteoForecastResponse response = forecastClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/v1/forecast")
                        .queryParam("latitude", latitude)
                        .queryParam("longitude", longitude)
                        .queryParam("current", "temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,is_day")
                        .queryParam("daily", "temperature_2m_max,temperature_2m_min,precipitation_probability_max,uv_index_max")
                        .queryParam("forecast_days", 1)
                        .queryParam("timezone", "auto")
                        .build())
                .retrieve()
                .body(OpenMeteoForecastResponse.class);

        if (response == null || response.getCurrent() == null || response.getDaily() == null) {
            log.error("Open-Meteo forecast returned nothing for {}, {}", latitude, longitude);
            throw new IllegalStateException("Failed to fetch current weather from Open-Meteo");
        }
        return response;
    }
}