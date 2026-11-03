package com.floracle.floracleapi.push;

import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.repository.UserRepository;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Sends a push to a vessel's owner when new alerts open, if they have notifications on. */
@Service
public class AlertPushNotifier {

    private final VesselRepository vessels;
    private final ZoneRepository zones;
    private final UserRepository users;
    private final PushGateway gateway;

    public AlertPushNotifier(VesselRepository vessels, ZoneRepository zones,
                             UserRepository users, PushGateway gateway) {
        this.vessels = vessels;
        this.zones = zones;
        this.users = users;
        this.gateway = gateway;
    }

    @Transactional(readOnly = true)
    public void notifyOpened(UUID vesselId, List<String> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        User owner = vessels.findById(vesselId)
                .map(Vessel::getZoneId)
                .flatMap(zones::findById)
                .map(Zone::getUserId)
                .flatMap(users::findById)
                .orElse(null);
        if (owner == null || Boolean.FALSE.equals(owner.getNotificationsEnabled())) {
            return;
        }
        String token = owner.getExpoPushToken();
        if (token == null || token.isBlank()) {
            return;
        }
        String body = messages.size() == 1
                ? messages.get(0)
                : messages.size() + " new alerts for your plants";
        gateway.send(token, "Floracle alert", body);
    }
}