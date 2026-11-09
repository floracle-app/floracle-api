package com.floracle.floracleapi.service;

import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.model.ZoneSensor;
import com.floracle.floracleapi.repository.ZoneDataRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import com.floracle.floracleapi.repository.ZoneSensorRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class ZoneService {
    private final ZoneRepository zoneRepository;
    private final ZoneSensorRepository zoneSensorRepository;
    private final ZoneDataRepository zoneDataRepository;

    @Autowired
    public ZoneService(ZoneRepository zoneRepository,
                       ZoneSensorRepository zoneSensorRepository,
                       ZoneDataRepository zoneDataRepository) {
        this.zoneRepository = zoneRepository;
        this.zoneSensorRepository = zoneSensorRepository;
        this.zoneDataRepository = zoneDataRepository;
    }

    public List<Zone> getAll(UUID id){
        return zoneRepository.findAll();
    }
    public List<Zone> getUserZones(UUID userId){
        return zoneRepository.getZonesByUserId(userId);
    }

    /**
     * Pairs a sensor to a zone, creating the sensor row if it has not been seen before. A sensor
     * already paired to another zone moves to this one. Readings the sensor sent before it was
     * paired are given this zone too.
     */
    @Transactional
    public ZoneSensor pairSensor(UUID zoneId, String sensorId) {
        if (sensorId == null || sensorId.isBlank()) {
            throw new IllegalArgumentException("sensorId is required");
        }
        zoneRepository.findById(zoneId)
                .orElseThrow(() -> new ResourceNotFound("Zone not found: " + zoneId));
        String id = sensorId.trim();
        ZoneSensor sensor = zoneSensorRepository.findById(id)
                .orElseGet(() -> ZoneSensor.builder().id(id).model("nano").build());
        sensor.setZoneId(zoneId);
        sensor.setPairedAt(LocalDateTime.now());
        ZoneSensor saved = zoneSensorRepository.save(sensor);
        zoneDataRepository.assignZoneToUnassigned(id, zoneId);
        return saved;
    }

}
