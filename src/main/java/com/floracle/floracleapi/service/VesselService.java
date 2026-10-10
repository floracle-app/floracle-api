package com.floracle.floracleapi.service;

import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.repository.VesselRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class VesselService {

    private final VesselRepository vesselRepository;

    @Autowired
    public VesselService(VesselRepository vesselRepository) {
        this.vesselRepository = vesselRepository;
    }

    public Vessel createVessel(Vessel vessel) {
        return vesselRepository.save(vessel);
    }

    public List<Vessel> getVesselsByZone(UUID zoneId) {
        return vesselRepository.findByZoneId(zoneId);
    }

    public Vessel getVesselById(UUID id) {
        return vesselRepository.findById(id).orElseThrow(() -> new RuntimeException("Vessel not found with id: " + id));
    }
}
