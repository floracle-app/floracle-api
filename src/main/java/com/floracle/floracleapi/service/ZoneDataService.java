package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.ZoneDataDto;
import com.floracle.floracleapi.model.ZoneData;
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

    public Optional<ZoneData> getZoneData(UUID id){
        return zoneDataRepository.findById(id);
    }
    public ZoneData saveZoneData(ZoneData zoneData){
        return zoneDataRepository.save(zoneData);
    }
    public void deleteZoneData(ZoneData zoneData){
        zoneDataRepository.delete(zoneData);
    }
    /** Readings from a sensor that is not paired to a zone yet are still stored, with no zone. */
    public ZoneData createZoneData(ZoneDataDto zoneDataDto){
        UUID zoneId = zoneSensorRepository.findById(zoneDataDto.getSensorId())
                .map(ZoneSensor::getZoneId)
                .orElse(null);
        ZoneData zoneData = ZoneData.builder()
                .zoneId(zoneId)
                .sensorId(zoneDataDto.getSensorId())
                .ambientTemperature(zoneDataDto.getAmbientTemperature())
                .ambientHumidity(zoneDataDto.getAmbientHumidity())
                .lux(zoneDataDto.getLux())
                .build();


        return zoneDataRepository.save(zoneData);
    }

    public List<ZoneData> findBySensor(String id){
        return zoneDataRepository.findBySensorId(id);
    }

}
