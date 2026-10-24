package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.VesselDataDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.VesselData;
import com.floracle.floracleapi.model.VesselSensor;
import com.floracle.floracleapi.repository.VesselDataRepository;
import com.floracle.floracleapi.repository.VesselSensorRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class VesselDataService {
    private final VesselDataRepository vesselDataRepository;
    private final VesselSensorRepository vesselSensorRepository;

    @Autowired
    public VesselDataService(VesselDataRepository vesselDataRepository,
                             VesselSensorRepository vesselSensorRepository) {
        this.vesselDataRepository = vesselDataRepository;
        this.vesselSensorRepository = vesselSensorRepository;
    }

    public List<VesselData> getAll(UUID vesselId) {
        return vesselDataRepository.findByVesselId(vesselId);
    }

    public VesselData saveVesselData(VesselData vesselData) {
        return vesselDataRepository.save(vesselData);
    }

    public void deleteVesselData(VesselData vesselData) {
        vesselDataRepository.delete(vesselData);
    }

    /** Resolves the vessel from the paired sensor and stamps the reading with the server time. */
    public VesselData createVesselData(VesselDataDto dto) {
        VesselData vesselData = VesselData.builder()
                .vesselId(findVesselId(dto.getSensorId()))
                .valTimestamp(LocalDateTime.now())
                .soilTemperature(dto.getSoilTemperature())
                .rawMoisture(dto.getRawMoisture())
                .moisturePercent(dto.getMoisturePercent())
                .build();
        return vesselDataRepository.save(vesselData);
    }

    public List<VesselData> findBySensor(String sensorId) {
        return vesselDataRepository.findByVesselId(findVesselId(sensorId));
    }

    private UUID findVesselId(String sensorId) {
        VesselSensor sensor = vesselSensorRepository.findById(sensorId)
                .orElseThrow(() -> new ResourceNotFound("Sensor not found: " + sensorId));
        if (sensor.getVessel() == null) {
            throw new ResourceNotFound("Sensor " + sensorId + " is not paired to a vessel");
        }
        return sensor.getVessel().getId();
    }
}
