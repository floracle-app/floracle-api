package com.floracle.floracleapi.push;

import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping("/api/users/{id}/push-token")
public class UserPushTokenController {

    public record PushTokenRequest(String token) {}

    private final UserRepository users;

    public UserPushTokenController(UserRepository users) {
        this.users = users;
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void save(@PathVariable UUID id, @RequestBody PushTokenRequest body) {
        String token = body.token() == null ? "" : body.token().trim();
        if (!token.startsWith("ExponentPushToken[") && !token.startsWith("ExpoPushToken[")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not an Expo push token");
        }
        User user = find(id);
        user.setExpoPushToken(token);
        users.save(user);
    }

    /** Call on sign-out so the next person on this phone does not get your alerts. */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(@PathVariable UUID id) {
        User user = find(id);
        user.setExpoPushToken(null);
        users.save(user);
    }

    private User find(UUID id) {
        return users.findById(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }
}