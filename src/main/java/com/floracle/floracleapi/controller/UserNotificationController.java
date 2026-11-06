package com.floracle.floracleapi.controller; // <- match UserController's package

import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping("/api/users/{id}/notifications")
public class UserNotificationController {

    public record NotificationSetting(boolean enabled) {}

    private final UserRepository users;

    public UserNotificationController(UserRepository users) {
        this.users = users;
    }

    @GetMapping
    public NotificationSetting get(@PathVariable UUID id) {
        return new NotificationSetting(isOn(find(id)));
    }

    @PatchMapping
    public NotificationSetting set(@PathVariable UUID id, @RequestBody NotificationSetting body) {
        User user = find(id);
        user.setNotificationsEnabled(body.enabled());
        users.save(user);
        return body;
    }

    private User find(UUID id) {
        return users.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private static boolean isOn(User user) {
        return user.getNotificationsEnabled() == null || user.getNotificationsEnabled();
    }
}