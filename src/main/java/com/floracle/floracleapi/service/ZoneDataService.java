package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.ZoneDataDto;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.repository.ZoneDataRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ZoneDataService {
    private final ZoneDataRepository zoneDataRepository;

    @Autowired
    public ZoneDataService(ZoneDataRepository zoneDataRepository) {
        this.zoneDataRepository = zoneDataRepository;
    }

    public List<ZoneData> getAll(Long id){
        return zoneDataRepository.findByZoneId(id);
    }

//    public Optional<ZoneData> getZoneData(Long id){
//        return zoneDataRepository.findById(id);
//    }
    public ZoneData saveZoneData(ZoneData zoneData){
        return zoneDataRepository.save(zoneData);
    }
    public void deleteZoneData(ZoneData zoneData){
        zoneDataRepository.delete(zoneData);
    }
//    public ZoneData createZoneData(ZoneDataDto zoneDataDto){
//        ZoneData zoneData = new ZoneData();
//
//
//
//        zoneData.setZoneId(zoneDataDto.getZoneId());
//        zoneData.setRawValue(zoneDataDto.getRawValue());
//        zoneData.setConvertedValue(zoneDataDto.getConvertedValue());
//        zoneData.setValTimestamp(LocalDateTime.now());
//
//        System.out.println(zoneData.toString());
//
//        ZoneData savedZoneData = zoneDataRepository.save(zoneData);
//
//        return savedZoneData;
//    }

}
