package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.ZoneDto;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.repository.ZoneDataRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class ZoneService {
    private final ZoneRepository zoneRepository;

    @Autowired
    public ZoneService(ZoneRepository zoneRepository) {
        this.zoneRepository = zoneRepository;
    }

    public List<Zone> getAll(UUID id){
        return zoneRepository.findAll();
    }
    public List<Zone> getUserZones(UUID userId){
        return zoneRepository.getZonesByUserId(userId);
    }
//    public List<ZoneDto> getDtoList(List<Zone> zones){
//
//    }


}
