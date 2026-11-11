package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.ZoneDataDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.model.ZoneDataId;
import com.floracle.floracleapi.model.ZoneSensor;
import com.floracle.floracleapi.repository.ZoneDataRepository;
import com.floracle.floracleapi.repository.ZoneSensorRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class ZoneDataService {
    private final ZoneDataRepository zoneDataRepository;
    private final ZoneSensorRepository zoneSensorRepository;

    @Autowired
    public ZoneDataService(ZoneDataRepository zoneDataRepository,
                           ZoneSensorRepository zoneSensorRepository) {
        this.zoneDataRepository = zoneDataRepository;
        this.zoneSensorRepository = zoneSensorRepository;
    }

    public List<ZoneData> getAll(UUID id){
        return zoneDataRepository.findByZoneId(id);
    }

    /** Newest reading for the zone the sensor is paired to, as a list of zero or one rows. */
    public List<ZoneData> findLatestBySensor(String sensorId) {
        return zoneDataRepository.findFirstByZoneIdOrderByValTimestampDesc(findZoneId(sensorId))
                .map(List::of)
                .orElseGet(List::of);
    }

    public Optional<ZoneData> getZoneData(ZoneDataId id){
        return zoneDataRepository.findById(id);
    }

    public ZoneData saveZoneData(ZoneData zoneData){
        return zoneDataRepository.save(zoneData);
    }

    public void deleteZoneData(ZoneData zoneData){
        zoneDataRepository.delete(zoneData);
    }

    public ZoneData createZoneData(ZoneDataDto zoneDataDto){
        ZoneData zoneData = ZoneData.builder()
                .zoneId(findZoneId(zoneDataDto.getSensorId()))
                .valTimestamp(LocalDateTime.now())
                .ambientTemperature(zoneDataDto.getAmbientTemperature())
                .ambientHumidity(zoneDataDto.getAmbientHumidity())
                .lux(zoneDataDto.getLux())
                .build();


        return zoneDataRepository.save(zoneData);
    }


    private UUID findZoneId(String sensorId) {
        ZoneSensor sensor = zoneSensorRepository.findById(sensorId)
                .orElseThrow(() -> new ResourceNotFound("Sensor not found: " + sensorId));
        if (sensor.getZone() == null) {
            throw new ResourceNotFound("Sensor " + sensorId + " is not paired to a vessel");
        }
        return sensor.getZone().getId();
    }

}
