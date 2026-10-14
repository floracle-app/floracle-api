package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.ZoneDataDto;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.repository.ZoneDataRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class ZoneDataService {
    private final ZoneDataRepository zoneDataRepository;

    @Autowired
    public ZoneDataService(ZoneDataRepository zoneDataRepository) {
        this.zoneDataRepository = zoneDataRepository;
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
    public ZoneData createZoneData(ZoneDataDto zoneDataDto){
        ZoneData zoneData = ZoneData.builder()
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
