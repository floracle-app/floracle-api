package com.floracle.floracleapi.service;

import com.floracle.floracleapi.alert.RecentReadingRepository;
import com.floracle.floracleapi.alert.VesselAlertRepository;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.WateringPredictionRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Deletes a vessel and everything attached to it: alerts, readings, predictions, and the sensor pairing. */
@Service
public class VesselDeletionService {

    private final VesselRepository vessels;
    private final ZoneRepository zones;
    private final VesselAlertRepository alerts;
    private final RecentReadingRepository readings;
    private final WateringPredictionRepository predictions;

    public VesselDeletionService(VesselRepository vessels, ZoneRepository zones,
                                 VesselAlertRepository alerts, RecentReadingRepository readings,
                                 WateringPredictionRepository predictions) {
        this.vessels = vessels;
        this.zones = zones;
        this.alerts = alerts;
        this.readings = readings;
        this.predictions = predictions;
    }

    @Transactional
    public void delete(UUID userId, UUID vesselId) {
        Vessel vessel = vessels.findById(vesselId)
                .orElseThrow(() -> new ResourceNotFound("Vessel not found"));

        UUID owner = vessel.getZoneId() == null ? null
                : zones.findById(vessel.getZoneId()).map(Zone::getUserId).orElse(null);
        if (owner == null || !owner.equals(userId)) {
            // Same answer as "not found" so we don't reveal other people's vessels.
            throw new ResourceNotFound("Vessel not found");
        }

        String sensorId = vessel.getSensor() == null ? null : vessel.getSensor().getId();
        alerts.deleteByVesselId(vesselId);
        readings.deleteAllForVessel(vesselId, sensorId);
        predictions.deleteByVesselId(vesselId);
        vessels.delete(vessel); // also removes the paired sensor row (cascade on Vessel.sensor)
    }
}
