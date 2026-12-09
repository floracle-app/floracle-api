package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.dto.ClimateDto;
import com.floracle.floracleapi.dto.UserResponseDto;
import com.floracle.floracleapi.model.Climate;
import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.repository.UserRepository;
import com.floracle.floracleapi.repository.ZoneRepository;
import com.floracle.floracleapi.service.ClimateService;
import com.floracle.floracleapi.service.SupabaseAuthService;
import com.floracle.floracleapi.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class UserAccountAndOAuthTest {

    private final UserRepository users = mock(UserRepository.class);
    private final ClimateService climateService = mock(ClimateService.class);
    private final ZoneRepository zones = mock(ZoneRepository.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder();
    private final UserService userService = new UserService(users, encoder, climateService);
    private final SupabaseAuthService supabaseAuth = mock(SupabaseAuthService.class);
    private final UserController controller = new UserController(userService, climateService, zones, encoder, supabaseAuth);

    private final UUID userId = UUID.randomUUID();

    @Test
    void updateUnits_persistsValidUnitsAndRejectsInvalid() {
        User existing = User.builder().id(userId).email("sahil@example.com").tempUnit("F").lightUnit("lux").potSizeUnit("in").build();
        when(users.findById(userId)).thenReturn(Optional.of(existing));
        when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponseDto updated = controller.updateUnits(userId, new UserController.UnitsUpdateRequest("C", "ppfd", "cm"));
        assertEquals("C", updated.getTempUnit());
        assertEquals("ppfd", updated.getLightUnit());
        assertEquals("cm", updated.getPotSizeUnit());

        ResponseStatusException bad = assertThrows(ResponseStatusException.class,
                () -> controller.updateUnits(userId, new UserController.UnitsUpdateRequest("K", null, null)));
        assertEquals(HttpStatus.BAD_REQUEST, bad.getStatusCode());
    }

    @Test
    void updatePassword_verifiesCurrentPasswordAndAllowsOAuthInitialSet() {
        User regular = User.builder().id(userId).password(encoder.encode("oldpassword1")).build();
        when(users.findById(userId)).thenReturn(Optional.of(regular));
        when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        ResponseStatusException wrong = assertThrows(ResponseStatusException.class,
                () -> controller.updatePassword(userId, new UserController.PasswordUpdateRequest("wrongpass", "newpassword1")));
        assertEquals(HttpStatus.UNAUTHORIZED, wrong.getStatusCode());

        ResponseEntity<Map<String, String>> ok = controller.updatePassword(
                userId, new UserController.PasswordUpdateRequest("oldpassword1", "newpassword1"));
        assertEquals(HttpStatus.OK, ok.getStatusCode());
        assertTrue(encoder.matches("newpassword1", regular.getPassword()));

        User oauthUser = User.builder().id(userId).password(UserService.OAUTH_PASSWORD_PREFIX + encoder.encode("rand")).build();
        when(users.findById(userId)).thenReturn(Optional.of(oauthUser));
        controller.updatePassword(userId, new UserController.PasswordUpdateRequest("", "myfirstpass1"));
        assertTrue(encoder.matches("myfirstpass1", oauthUser.getPassword()));
    }

    @Test
    void supabaseOAuth_linksExistingUserOrPromptsZipThenCreatesNewUser() {
        SupabaseAuthService.SupabaseIdentity identity =
                new SupabaseAuthService.SupabaseIdentity("google.user@gmail.com", "Sahil", "Kamal");
        when(supabaseAuth.verifyAccessToken("tok-123")).thenReturn(identity);

        // 1) New user without ZIP gets 422 ZIP_REQUIRED before insertion.
        when(users.findByEmail("google.user@gmail.com")).thenReturn(Optional.empty());
        ResponseEntity<?> missingZip = controller.loginWithSupabase(new UserController.SupabaseOAuthRequest("tok-123", null));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, missingZip.getStatusCode());
        assertEquals("ZIP_REQUIRED", ((Map<?, ?>) missingZip.getBody()).get("code"));
        verify(users, never()).save(any());

        // 2) Supplying 5-digit ZIP creates Climate + User with {oauth} prefix and returns isNewUser=true.
        Climate climate = new Climate();
        when(climateService.createClimate("10001")).thenReturn(climate);
        when(climateService.getClimateDto(climate)).thenReturn(ClimateDto.builder().minTempCelsius(10.0).build());
        when(users.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(userId);
            return u;
        });

        ResponseEntity<?> createdRes = controller.loginWithSupabase(new UserController.SupabaseOAuthRequest("tok-123", "10001"));
        assertEquals(HttpStatus.OK, createdRes.getStatusCode());
        UserController.SupabaseOAuthResponse created = (UserController.SupabaseOAuthResponse) createdRes.getBody();
        assertTrue(created.isNewUser());
        assertEquals("google.user@gmail.com", created.user().getEmail());
        assertEquals("10001", created.user().getZipcode());

        // 3) Returning user is matched cleanly with isNewUser=false.
        User existing = User.builder().id(userId).email("google.user@gmail.com").firstName("Sahil").lastName("Kamal")
                .zipcode("10001").tempUnit("C").lightUnit("lux").potSizeUnit("in").build();
        when(users.findByEmail("google.user@gmail.com")).thenReturn(Optional.of(existing));
        ResponseEntity<?> existingRes = controller.loginWithSupabase(new UserController.SupabaseOAuthRequest("tok-123", null));
        UserController.SupabaseOAuthResponse loggedIn = (UserController.SupabaseOAuthResponse) existingRes.getBody();
        assertFalse(loggedIn.isNewUser());
        assertEquals("C", loggedIn.user().getTempUnit());
    }

    @Test
    void supabaseAuthService_verifiesUserAndDerivesProjectUrl() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://projref.supabase.co/auth/v1/user"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer jwt-abc"))
                .andExpect(header("apikey", "anon-xyz"))
                .andRespond(withSuccess(
                        "{\"email\":\"Alex@Example.com\",\"user_metadata\":{\"full_name\":\"Alex Rivera\"}}",
                        MediaType.APPLICATION_JSON));

        SupabaseAuthService service = new SupabaseAuthService("https://projref.supabase.co", "anon-xyz", builder);
        SupabaseAuthService.SupabaseIdentity id = service.verifyAccessToken("jwt-abc");
        assertEquals("alex@example.com", id.email());
        assertEquals("Alex", id.firstName());
        assertEquals("Rivera", id.lastName());
        server.verify();

        // When no anon key is configured, returns 503 cleanly instead of forging auth.
        SupabaseAuthService unconfigured = new SupabaseAuthService("https://projref.supabase.co", "", RestClient.builder());
        ResponseStatusException noKey = assertThrows(ResponseStatusException.class, () -> unconfigured.verifyAccessToken("jwt-abc"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, noKey.getStatusCode());

        // Spring Boot autowired constructor derives Supabase URL from JDBC ?user= or default project ref.
        assertEquals("https://projfromurl.supabase.co", SupabaseAuthService.resolveUrl(
                "", "", "jdbc:postgresql://aws-0-us-east-1.pooler.supabase.com:6543/postgres?user=postgres.projfromurl&password=pw"));
        assertEquals("https://ikuubgqqgikpsmyvpalg.supabase.co",
                SupabaseAuthService.resolveUrl("", "", ""));
        assertTrue(SupabaseAuthService.resolveAnonKey("").startsWith("sb_publishable_"));
    }
}
