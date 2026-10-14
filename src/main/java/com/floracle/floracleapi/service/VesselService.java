package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.VesselDataDto;
import com.floracle.floracleapi.dto.VesselDto;
import com.floracle.floracleapi.dto.ZoneDataDto;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.VesselData;
import com.floracle.floracleapi.model.VesselSensor;
import com.floracle.floracleapi.model.ZoneData;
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

    public Vessel createVessel(VesselDto vesselDto) {
        //HACKY - ONLY FOR DEMO - Hardcode the Nano
        String sensorId = "E8:F6:0A:D5:13:44";
        VesselSensor sensor = vesselSensorRepository.findById(sensorId).orElseGet(()->{
            return VesselSensor.builder()
                    .id(sensorId)
                    .model("nano")
                    .build();
        });
        Vessel vessel = Vessel.builder()
                .zoneId(vesselDto.getZoneId())
                .plantId(vesselDto.getPlantId())
                .vesselLabel(vesselDto.getVesselLabel())
                .soilType(vesselDto.getSoilType())
                .vesselSize(vesselDto.getVesselSize())
                .photoUrl(vesselDto.getPhotoUrl())
                .sensor(sensor)
                .build();
        sensor.setVessel(vessel);
        return vesselRepository.save(vessel);
    }

    public List<Vessel> getVesselsByZone(UUID zoneId) {
        return vesselRepository.findByZoneId(zoneId);
    }

    public Vessel getVesselById(UUID id) {
        return vesselRepository.findById(id).orElseThrow(() -> new RuntimeException("Vessel not found with id: " + id));
    }

}
