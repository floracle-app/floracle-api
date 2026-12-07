package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/users/{id}/notifications")
public class UserNotificationController {

    /** nudgeTime: morning, evening, only_problems or never. Null on a PATCH leaves it unchanged. */
    public record NotificationSetting(boolean enabled, String nudgeTime) {}

    private static final Set<String> NUDGE_TIMES =
            Set.of("morning", "evening", "only_problems", "never");

    private final UserRepository users;

    public UserNotificationController(UserRepository users) {
        this.users = users;
    }

    @GetMapping
    public NotificationSetting get(@PathVariable UUID id) {
        User user = find(id);
        return new NotificationSetting(isOn(user), user.getNudgeTime());
    }

    @PatchMapping
    public NotificationSetting set(@PathVariable UUID id, @RequestBody NotificationSetting body) {
        User user = find(id);
        user.setNotificationsEnabled(body.enabled());
        if (body.nudgeTime() != null) {
            if (!NUDGE_TIMES.contains(body.nudgeTime())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown nudgeTime");
            }
            user.setNudgeTime(body.nudgeTime());
        }
        users.save(user);
        return new NotificationSetting(isOn(user), user.getNudgeTime());
    }

    private User find(UUID id) {
        return users.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private static boolean isOn(User user) {
        return user.getNotificationsEnabled() == null || user.getNotificationsEnabled();
    }
}
