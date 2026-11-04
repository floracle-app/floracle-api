package com.floracle.floracleapi.push;

import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserPushTokenControllerTest {

    private final UserRepository users = mock(UserRepository.class);
    private final UserPushTokenController controller = new UserPushTokenController(users);
    private final UUID id = UUID.randomUUID();

    @Test
    void savesAValidToken() {
        when(users.findById(id)).thenReturn(Optional.of(User.builder().id(id).build()));

        controller.save(id, new UserPushTokenController.PushTokenRequest(" ExponentPushToken[abc] "));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertEquals("ExponentPushToken[abc]", saved.getValue().getExpoPushToken());
    }

    @Test
    void rejectsSomethingThatIsNotAnExpoToken() {
        assertThrows(ResponseStatusException.class,
                () -> controller.save(id, new UserPushTokenController.PushTokenRequest("hello")));
        verify(users, never()).save(any());
    }

    @Test
    void clearsTheToken() {
        when(users.findById(id)).thenReturn(Optional.of(
                User.builder().id(id).expoPushToken("ExponentPushToken[abc]").build()));

        controller.clear(id);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertNull(saved.getValue().getExpoPushToken());
    }

    @Test
    void unknownUserIs404() {
        when(users.findById(id)).thenReturn(Optional.empty());
        assertThrows(ResponseStatusException.class, () -> controller.clear(id));
    }
}