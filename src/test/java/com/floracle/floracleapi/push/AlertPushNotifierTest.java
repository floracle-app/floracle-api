package com.floracle.floracleapi.push;

import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.repository.UserRepository;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AlertPushNotifierTest {

    private final VesselRepository vessels = mock(VesselRepository.class);
    private final ZoneRepository zones = mock(ZoneRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final PushGateway gateway = mock(PushGateway.class);
    private final AlertPushNotifier notifier = new AlertPushNotifier(vessels, zones, users, gateway);

    private final UUID vesselId = UUID.randomUUID();
    private final UUID zoneId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    private void givenOwner(User user) {
        when(vessels.findById(vesselId)).thenReturn(Optional.of(
                Vessel.builder().id(vesselId).zoneId(zoneId).build()));
        when(zones.findById(zoneId)).thenReturn(Optional.of(
                Zone.builder().id(zoneId).userId(userId).name("Kitchen").build()));
        when(users.findById(userId)).thenReturn(Optional.of(user));
    }

    private static User user(Boolean enabled, String token) {
        return User.builder().notificationsEnabled(enabled).expoPushToken(token).build();
    }
}