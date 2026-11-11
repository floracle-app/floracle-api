package com.floracle.floracleapi.service;

import com.floracle.floracleapi.APIclients.OpenMeteoForecastClient;
import com.floracle.floracleapi.dto.OpenMeteoForecastResponse;
import com.floracle.floracleapi.dto.WeatherDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class WeatherService {
    private static final Duration CACHE_TTL = Duration.ofHours(1);

    private final OpenMeteoForecastClient forecastClient;
    private final Map<String, WeatherDTO> cache = new ConcurrentHashMap<>();

    public WeatherDTO getWeather(double latitude, double longitude) {
        // round to 1 decimal (~11 km) so nearby users share one cached answer
        String key = String.format(Locale.US, "%.1f_%.1f", latitude, longitude);

        WeatherDTO cached = cache.get(key);
        if (cached != null && Duration.between(cached.getFetchedAt(), Instant.now()).compareTo(CACHE_TTL) < 0) {
            return cached; // fresh enough: no call to Open-Meteo
        }

        try {
            OpenMeteoForecastResponse r = forecastClient.fetchCurrent(latitude, longitude);
            WeatherDTO fresh = WeatherDTO.builder()
                    .temperatureC(r.getCurrent().getTemperature2m())
                    .feelsLikeC(r.getCurrent().getApparentTemperature())
                    .humidity(r.getCurrent().getRelativeHumidity2m())
                    .weatherCode(r.getCurrent().getWeatherCode())
                    .daytime(r.getCurrent().getIsDay() != null && r.getCurrent().getIsDay() == 1)
                    .highC(r.getDaily().getTemperature2mMax().get(0))
                    .lowC(r.getDaily().getTemperature2mMin().get(0))
                    .precipProbability(r.getDaily().getPrecipitationProbabilityMax().get(0))
                    .uvIndexMax(r.getDaily().getUvIndexMax().get(0))
                    .fetchedAt(Instant.now())
                    .build();
            cache.put(key, fresh);
            return fresh;
        } catch (RuntimeException e) {
            log.warn("Weather fetch failed for {}: {}", key, e.getMessage());
            if (cached != null) return cached; // better old data than none
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Weather unavailable right now");
        }
    }
}