package com.floracle.floracleapi.push;

import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.model.Vessel;
import com.floracle.floracleapi.model.Zone;
import com.floracle.floracleapi.repository.UserRepository;
import com.floracle.floracleapi.repository.VesselRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sends a push to a vessel's owner when new alerts open, if they have notifications on.
 * Users who chose Morning or Night only get pushes inside those hours; pushes outside
 * them are silenced (the alerts still show in the app).
 */
@Service
public class AlertPushNotifier {

    private static final Logger log = LoggerFactory.getLogger(AlertPushNotifier.class);

    private final VesselRepository vessels;
    private final ZoneRepository zones;
    private final UserRepository users;
    private final PushGateway gateway;

    @Value("${floracle.alerts.timezone:America/New_York}")
    private String timezone = "America/New_York";
    @Value("${floracle.alerts.morning-hour:8}")
    private int morningHour = 8;
    @Value("${floracle.alerts.evening-hour:18}")
    private int eveningHour = 18;

    private final Map<UUID, List<String>> held = new ConcurrentHashMap<>();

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
        if (!withinChosenHours(owner)) {
            log.info("Silencing {} alert push(es) for user {} outside their {} hours",
                    messages.size(), owner.getId(), owner.getNudgeTime());
            return;
        }
        gateway.send(token, "Floracle alert", bodyFor(messages));
    }

    /** Sends the held alerts of users whose chosen hour has come (or who now want them right away). */
    @Scheduled(
            fixedDelayString = "${floracle.alerts.digest-interval-ms:300000}",
            initialDelayString = "${floracle.alerts.digest-initial-delay-ms:60000}")
    public void flushHeld() {
        for (UUID userId : List.copyOf(held.keySet())) {
            User user = users.findById(userId).orElse(null);
            if (user == null || Boolean.FALSE.equals(user.getNotificationsEnabled())) {
                held.remove(userId);
                continue;
            }
            Integer hour = windowHour(user);
            if (hour != null && !inWindow(hour)) {
                continue;
            }
            List<String> messages = held.remove(userId);
            String token = user.getExpoPushToken();
            if (messages == null || messages.isEmpty() || token == null || token.isBlank()) {
                continue;
            }
            List<String> unique = messages.stream().distinct().toList();
            gateway.send(token, "Floracle alerts", bodyFor(unique));
            log.info("Sent held alerts ({}) to user {}", unique.size(), userId);
        }
    }

    /** The hour a user wants their alerts in, or null to send right away. */
    private Integer windowHour(User user) {
        String nudge = user.getNudgeTime();
        if ("morning".equals(nudge)) return morningHour;
        if ("evening".equals(nudge)) return eveningHour;
        return null;
    }

    private boolean inWindow(int hour) {
        return ZonedDateTime.now(ZoneId.of(timezone)).getHour() == hour;
    }

    /** Morning runs from morningHour to eveningHour, Night from eveningHour to morningHour. Anything else sends any time. */
    private boolean withinChosenHours(User user) {
        String nudge = user.getNudgeTime();
        int now = ZonedDateTime.now(ZoneId.of(timezone)).getHour();
        if ("morning".equals(nudge)) return isBetween(now, morningHour, eveningHour);
        if ("evening".equals(nudge)) return isBetween(now, eveningHour, morningHour);
        return true;
    }

    private static boolean isBetween(int hour, int start, int end) {
        return start <= end ? hour >= start && hour < end : hour >= start || hour < end;
    }

    private static String bodyFor(List<String> messages) {
        return messages.size() == 1
                ? messages.get(0)
                : messages.size() + " new alerts for your plants";
    }
}