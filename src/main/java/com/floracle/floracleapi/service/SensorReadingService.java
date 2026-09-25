package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.SensorReadingRequest;
import com.floracle.floracleapi.dto.SensorReadingResponse;
import com.floracle.floracleapi.model.Sensor;
import com.floracle.floracleapi.model.SensorReading;
import com.floracle.floracleapi.repository.SensorReadingRepository;
import com.floracle.floracleapi.repository.SensorRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.NoSuchElementException;

@Service
public class SensorReadingService {

    private final SensorRepository sensorRepository;
    private final SensorReadingRepository sensorReadingRepository;

    public SensorReadingService(SensorRepository sensorRepository,
                                SensorReadingRepository sensorReadingRepository) {
        this.sensorRepository = sensorRepository;
        this.sensorReadingRepository = sensorReadingRepository;
    }

    public SensorReadingResponse saveReading(Long sensorId, SensorReadingRequest request) {
        Sensor sensor = sensorRepository.findById(sensorId)
                .orElseThrow(() -> new NoSuchElementException("No sensor found with id " + sensorId));

        SensorReading reading = new SensorReading();
        reading.setSensor(sensor);
        reading.setTimestamp(request.getTimestamp() != null ? request.getTimestamp() : LocalDateTime.now());

        reading.setSoilHumidityRaw(request.getSoilHumidityRaw());
        reading.setSoilHumidityClean(toClean(request.getSoilHumidityRaw(), sensor));

        // TODO: soil humidity is the only metric calibrated against the sensor's
        // low/high right now. These pass through raw = clean until the team
        // defines calibration/units for the rest.
        reading.setSoilConductivityRaw(request.getSoilConductivityRaw());
        reading.setSoilConductivityClean(toDouble(request.getSoilConductivityRaw()));
        reading.setLightRaw(request.getLightRaw());
        reading.setLightClean(toDouble(request.getLightRaw()));
        reading.setEnvHumidityRaw(request.getEnvHumidityRaw());
        reading.setEnvHumidityClean(toDouble(request.getEnvHumidityRaw()));
        reading.setEnvTempRaw(request.getEnvTempRaw());
        reading.setEnvTempClean(toDouble(request.getEnvTempRaw()));

        sensor.setLastSeenAt(LocalDateTime.now());
        sensorRepository.save(sensor);

        return toResponse(sensorReadingRepository.save(reading));
    }

    public SensorReadingResponse getLatestReading(Long sensorId) {
        SensorReading reading = sensorReadingRepository
                .findTopBySensor_IdOrderByTimestampDesc(sensorId)
                .orElseThrow(() -> new NoSuchElementException("No readings found yet for sensor " + sensorId));
        return toResponse(reading);
    }

    private Double toClean(Integer raw, Sensor sensor) {
        if (raw == null || sensor.getCalibrationLow() == null || sensor.getCalibrationHigh() == null) return null;
        int low = sensor.getCalibrationLow();
        int high = sensor.getCalibrationHigh();
        if (high == low) return null;
        double percent = ((double) (raw - low) / (high - low)) * 100.0;
        return Math.max(0.0, Math.min(100.0, percent));
    }

    private Double toDouble(Integer raw) {
        return raw != null ? raw.doubleValue() : null;
    }

    private SensorReadingResponse toResponse(SensorReading reading) {
        SensorReadingResponse r = new SensorReadingResponse();
        r.setId(reading.getId());
        r.setSensorId(reading.getSensor().getId());
        r.setTimestamp(reading.getTimestamp());
        r.setSoilHumidityClean(reading.getSoilHumidityClean());
        r.setSoilConductivityClean(reading.getSoilConductivityClean());
        r.setLightClean(reading.getLightClean());
        r.setEnvHumidityClean(reading.getEnvHumidityClean());
        r.setEnvTempClean(reading.getEnvTempClean());
        return r;
    }
}
