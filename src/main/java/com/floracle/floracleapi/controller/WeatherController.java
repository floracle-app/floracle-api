package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.dto.WeatherDTO;
import com.floracle.floracleapi.model.ZipCode;
import com.floracle.floracleapi.service.WeatherService;
import com.floracle.floracleapi.service.ZipCodeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class WeatherController {
    private final ZipCodeService zipCodeService;
    private final WeatherService weatherService;

    @GetMapping("/weather")
    public WeatherDTO getWeather(@RequestParam String zip) {
        ZipCode location = zipCodeService.getZipCodeData(zip); // 404 if the zip isn't in our table
        return weatherService.getWeather(location.getLatitude(), location.getLongitude());
    }
}