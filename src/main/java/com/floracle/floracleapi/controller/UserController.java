package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.dto.ClimateDto;
import com.floracle.floracleapi.dto.CreateUserDto;
import com.floracle.floracleapi.dto.LoginRequest;
import com.floracle.floracleapi.dto.UserResponseDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.repository.ZoneRepository;
import com.floracle.floracleapi.service.ClimateService;
import com.floracle.floracleapi.service.SupabaseAuthService;
import com.floracle.floracleapi.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping(path = "/api/users")
public class UserController {
    private static final Logger logger = LoggerFactory.getLogger(UserController.class);
    private final UserService userService;
    private final ClimateService climateService;
    private final ZoneRepository zoneRepository;
    private final PasswordEncoder passwordEncoder;
    private final SupabaseAuthService supabaseAuthService;

    public record UnitsUpdateRequest(String tempUnit, String lightUnit, String potSizeUnit) {}
    public record PasswordUpdateRequest(String currentPassword, String newPassword) {}
    public record SupabaseOAuthRequest(String accessToken, String zipcode) {}
    public record SupabaseOAuthResponse(UserResponseDto user, boolean isNewUser) {}

    @Autowired
    public UserController(
            UserService userService,
            ClimateService climateService,
            ZoneRepository zoneRepository,
            PasswordEncoder passwordEncoder,
            SupabaseAuthService supabaseAuthService) {
        this.userService = userService;
        this.climateService = climateService;
        this.zoneRepository = zoneRepository;
        this.passwordEncoder = passwordEncoder;
        this.supabaseAuthService = supabaseAuthService;
    }

    @PostMapping("/create")
    public UserResponseDto createUser(@RequestBody CreateUserDto userDto){
        User user = userService.createUser(userDto);
        logger.info("Creating new user: {}",  user.getFirstName());
        return toResponseDto(user);
    }

    @GetMapping("/{id}")
    public UserResponseDto getUser(@PathVariable String id){
        UUID userId = UUID.fromString(id);
        User user = userService.getUser(userId).orElseThrow(() -> new ResourceNotFound("User not found with id: " + id));
        return toResponseDto(user);
    }

    @PostMapping("/login")
    public UserResponseDto login(@RequestBody LoginRequest loginRequest) {
        String email = loginRequest.getEmail().trim().toLowerCase();
        String password = loginRequest.getPassword();
        logger.info("Processing request for user: {}", email );
        Optional<User> userOpt = userService.getUserByEmail(email);
        if (userOpt.isEmpty()) {
            throw new ResourceNotFound("Invalid credentials");
        }

        User user = userOpt.get();
        if (user.getPassword() == null || !passwordEncoder.matches(password, user.getPassword())) {
            throw new ResourceNotFound("Invalid credentials");
        }

        return toResponseDto(user);
    }

    @PatchMapping("/{id}/units")
    public UserResponseDto updateUnits(@PathVariable UUID id, @RequestBody UnitsUpdateRequest request) {
        User updated = userService.updateUnits(id, request.tempUnit(), request.lightUnit(), request.potSizeUnit());
        return toResponseDto(updated);
    }

    @PatchMapping("/{id}/password")
    public ResponseEntity<Map<String, String>> updatePassword(
            @PathVariable UUID id,
            @RequestBody PasswordUpdateRequest request) {
        userService.updatePassword(id, request.currentPassword(), request.newPassword());
        return ResponseEntity.ok(Map.of("message", "Password updated."));
    }

    @PostMapping("/oauth/supabase")
    public ResponseEntity<?> loginWithSupabase(@RequestBody SupabaseOAuthRequest request) {
        SupabaseAuthService.SupabaseIdentity identity =
                supabaseAuthService.verifyAccessToken(request.accessToken());
        try {
            UserService.OAuthUserResult result = userService.findOrCreateOAuthUser(identity, request.zipcode());
            return ResponseEntity.ok(new SupabaseOAuthResponse(toResponseDto(result.user()), result.newUser()));
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode().value() == HttpStatus.UNPROCESSABLE_ENTITY.value()) {
                return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(Map.of(
                        "code", "ZIP_REQUIRED",
                        "message", "Enter your 5-digit ZIP code to finish creating your Floracle account.",
                        "email", identity.email(),
                        "firstName", identity.firstName(),
                        "lastName", identity.lastName()));
            }
            throw ex;
        }
    }

    private UserResponseDto toResponseDto(User user) {
        return UserResponseDto.builder()
                .id(user.getId().toString())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .email(user.getEmail())
                .zipcode(user.getZipcode())
                .tempUnit(user.getTempUnit())
                .lightUnit(user.getLightUnit())
                .potSizeUnit(user.getPotSizeUnit())
                .climate(user.getClimate() != null ? climateService.getClimateDto(user.getClimate()) : null)
                .build();
    }
}