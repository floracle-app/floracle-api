package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.VesselDataDto;
import com.floracle.floracleapi.dto.ZoneDataDto;
import com.floracle.floracleapi.model.VesselData;
import com.floracle.floracleapi.model.ZoneData;
import com.floracle.floracleapi.repository.VesselDataRepository;
import com.floracle.floracleapi.repository.ZoneDataRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class VesselDataService {
    private final VesselDataRepository vesselDataRepository;

    @Autowired
    public VesselDataService(VesselDataRepository vesselDataRepository) {
        this.vesselDataRepository = vesselDataRepository;
    }

    public List<VesselData> getAll(UUID id){
        return vesselDataRepository.findByVesselId(id);
    }

//    public Optional<ZoneData> getZoneData(Long id){
//        return zoneDataRepository.findById(id);
//    }
    public VesselData saveZoneData(VesselData vesselData){
        return vesselDataRepository.save(vesselData);
    }
    public void deleteZoneData(VesselData vesselData){
        vesselDataRepository.delete(vesselData);
    }
//    public VesselData createZoneData(VesselDataDto vesselDataDto){
//        VesselData vesselData = VesselData.builder()
//                .vesselId() =
//                .build();
//
//
//
//        VesselData savedZoneData = vesselDataRepository.save(vesselData);
//
//        return savedZoneData;
//    }

}
