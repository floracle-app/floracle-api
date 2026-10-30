package com.floracle.floracleapi.alert;

import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Finds the vessels that belong to a user: user -> zones -> vessels. */
@Component
public class UserVesselLookup {

    private final ZoneRepository zones;
    private final VesselRepository vessels;

    public UserVesselLookup(ZoneRepository zones, VesselRepository vessels) {
        this.zones = zones;
        this.vessels = vessels;
    }

    public Set<UUID> vesselIdsFor(UUID userId) {
        return zones.getZonesByUserId(userId).stream()
                .flatMap(zone -> vessels.findByZoneId(zone.getId()).stream())
                .map(Vessel::getId)
                .collect(Collectors.toSet());
    }
}