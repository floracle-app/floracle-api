package com.floracle.floracleapi.service;


import com.floracle.floracleapi.dto.CreateVesselDto;
import com.floracle.floracleapi.dto.VesselDto;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.VesselSensor;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.VesselSensorRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class VesselService {

    private final VesselRepository vesselRepository;
    private final VesselSensorRepository vesselSensorRepository;

    @Autowired
    public VesselService(VesselRepository vesselRepository, VesselSensorRepository vesselSensorRepository) {
        this.vesselRepository = vesselRepository;
        this.vesselSensorRepository = vesselSensorRepository;
    }

    public Vessel createVessel(CreateVesselDto vesselDto) {
        System.out.println("got  here: create service");
        Vessel vessel = Vessel.builder()
                .zoneId(UUID.fromString(vesselDto.getZoneId()))
                .plantId(parseUuid(vesselDto.getPlantId()))
                .vesselLabel(vesselDto.getVesselLabel())
                .vesselSize(vesselDto.getVesselSize())
                .build();
        String sensorId = vesselDto.getSensorId();
        if (sensorId != null && !sensorId.isBlank()) {
            String id = sensorId.trim();
            VesselSensor sensor = vesselSensorRepository.findById(id).orElseGet(()-> VesselSensor.builder()
                    .id(id)
                    .model("nano")
                    .build());
            sensor.setVessel(vessel);
            vessel.setSensor(sensor);
        }
        return vesselRepository.save(vessel);
    }

    private static UUID parseUuid(String value) {
        return value == null || value.isBlank() ? null : UUID.fromString(value.trim());
    }

    public List<Vessel> getVesselsByZone(UUID zoneId) {
        return vesselRepository.findByZoneId(zoneId);
    }

    public Vessel getVesselById(UUID id) {
        return vesselRepository.findById(id).orElseThrow(() -> new RuntimeException("Vessel not found with id: " + id));
    }

}
