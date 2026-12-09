package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserNotificationControllerTest {

    private final UserRepository users = mock(UserRepository.class);
    private final UserNotificationController controller = new UserNotificationController(users);
    private final UUID id = UUID.randomUUID();

    @Test
    void get_returnsFalseWhenTurnedOff() {
        when(users.findById(id)).thenReturn(Optional.of(
                User.builder().id(id).notificationsEnabled(false).build()));
        assertFalse(controller.get(id).enabled());
    }

    @Test
    void get_defaultsToOnWhenNeverSet() {
        when(users.findById(id)).thenReturn(Optional.of(
                User.builder().id(id).notificationsEnabled(null).build()));
        assertTrue(controller.get(id).enabled());
    }

    @Test
    void set_savesTheNewValue() {
        when(users.findById(id)).thenReturn(Optional.of(
                User.builder().id(id).notificationsEnabled(true).build()));

        controller.set(id, new UserNotificationController.NotificationSetting(false, null));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertFalse(saved.getValue().getNotificationsEnabled());
    }

    @Test
    void unknownUser_is404() {
        when(users.findById(id)).thenReturn(Optional.empty());
        assertThrows(ResponseStatusException.class, () -> controller.get(id));
    }
}