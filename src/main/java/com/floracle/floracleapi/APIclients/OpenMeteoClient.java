package com.floracle.floracleapi.APIclients;

import com.floracle.floracleapi.dto.OpenMeteoArchiveResponse;
import com.floracle.floracleapi.model.Climate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

@Component
@RequiredArgsConstructor
@Slf4j
public class OpenMeteoClient {
    private static final double MJ_TO_MMOL_FACTOR = 2180.0; // 1 MJ/m² ≈ 2,180 mmol/m² PAR
    private final RestClient archiveClient = RestClient.create("https://archive-api.open-meteo.com");

    public Climate fetchHistoricalBaseline(double latitude, double longitude) {
        double roundedLat = Math.round(latitude * 10.0) / 10.0;
        double roundedLon = Math.round(longitude * 10.0) / 10.0;
        String regionId = String.format(Locale.US, "GRID_%.1f_%.1f", roundedLat, roundedLon);

        String startDate = LocalDate.now().minusYears(3).withDayOfYear(1).toString();
        String endDate = LocalDate.now().minusYears(1).withDayOfYear(365).toString();

        OpenMeteoArchiveResponse response = archiveClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/v1/archive")
                        .queryParam("latitude", roundedLat)
                        .queryParam("longitude", roundedLon)
                        .queryParam("start_date", startDate)
                        .queryParam("end_date", endDate)
                        .queryParam("daily", "shortwave_radiation_sum,temperature_2m_min,temperature_2m_max")
                        .queryParam("timezone", "auto")
                        .build())
                .retrieve()
                .body(OpenMeteoArchiveResponse.class);

        if (response == null || response.getDaily() == null) {
            log.error("Failed to retrieve metrics from Open-Meteo for coordinates: {}, {}", roundedLat, roundedLon);
            throw new IllegalStateException("Failed to fetch climate data from Open-Meteo API");
        }

        List<Double> solarSums = response.getDaily().getShortwaveRadiationSum();
        List<Double> minTemps = response.getDaily().getTemperature2mMin();
        List<Double> maxTemps = response.getDaily().getTemperature2mMax();

        // 1. Solar Radiation Baselines
        double winterSolarAvg = solarSums.stream()
                .mapToDouble(val -> val * MJ_TO_MMOL_FACTOR)
                .filter(val -> val > 0)
                .sorted()
                .limit(solarSums.size() / 4)
                .average()
                .orElse(0.0);

        double summerSolarAvg = solarSums.stream()
                .mapToDouble(val -> val * MJ_TO_MMOL_FACTOR)
                .sorted()
                .skip((solarSums.size() * 3) / 4)
                .average()
                .orElse(0.0);

        // 2. Temperature Extremes
        double minTempC = minTemps.stream().mapToDouble(Double::doubleValue).min().orElse(0.0);
        double maxTempC = maxTemps.stream().mapToDouble(Double::doubleValue).max().orElse(0.0);

        return Climate.builder()
                .regionId(regionId)
                .latitude(roundedLat)
                .longitude(roundedLon)
                .winterSolarAvg(winterSolarAvg)
                .summerSolarAvg(summerSolarAvg)
                .minTempC(minTempC)
                .maxTempC(maxTempC)
                .build();
    }
}