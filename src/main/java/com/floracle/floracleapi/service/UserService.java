package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.CreateUserDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.Climate;
import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class UserService {

    public static final String OAUTH_PASSWORD_PREFIX = "{oauth}";
    private static final Set<String> TEMP_UNITS = Set.of("F", "C");
    private static final Set<String> LIGHT_UNITS = Set.of("lux", "ppfd");
    private static final Set<String> POT_UNITS = Set.of("in", "cm");

    public record OAuthUserResult(User user, boolean newUser) {}

    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final ClimateService climateService;
    @Autowired
    public UserService(UserRepository userRepository,  PasswordEncoder passwordEncoder, ClimateService climateService){
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.climateService = climateService;
    }

    public List<User> getAllUsers(){
        return userRepository.findAll();
    }
    public Optional<User> getUser(UUID id){
        return userRepository.findById(id);
    }
    public User saveUser(User user){
        return userRepository.save(user);
    }
    public void deleteUser(User user){
        userRepository.delete(user);
    }
    public Optional<User> getUserByEmail(String email){
        return userRepository.findByEmail(email);
    }
    public User createUser(CreateUserDto userDto) {
        String email = userDto.getEmail().trim().toLowerCase();
        Optional<User> existingUser = userRepository.findByEmail(email);
        if (existingUser.isPresent()) {
            throw new IllegalArgumentException("Email already registered.");
        }
        Climate climate = climateService.createClimate(userDto.getZipcode());

        //password hasher
        String hashedPassword = passwordEncoder.encode(userDto.getPassword());

        User user = User.builder()
                .firstName(userDto.getFirstName())
                .lastName(userDto.getLastName())
                .email(email)
                .zipcode(userDto.getZipcode())
                .password(hashedPassword)
                .climate(climate)
                .build();

        return saveUser(user);
    }

    /** Updates preferred display units after validating allowed values. */
    public User updateUnits(UUID id, String tempUnit, String lightUnit, String potSizeUnit) {
        User user = getUser(id).orElseThrow(() -> new ResourceNotFound("User not found with id: " + id));
        if (tempUnit != null) {
            if (!TEMP_UNITS.contains(tempUnit)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "tempUnit must be F or C.");
            }
            user.setTempUnit(tempUnit);
        }
        if (lightUnit != null) {
            if (!LIGHT_UNITS.contains(lightUnit)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "lightUnit must be lux or ppfd.");
            }
            user.setLightUnit(lightUnit);
        }
        if (potSizeUnit != null) {
            if (!POT_UNITS.contains(potSizeUnit)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "potSizeUnit must be in or cm.");
            }
            user.setPotSizeUnit(potSizeUnit);
        }
        return saveUser(user);
    }

    /** Updates a user's password after verifying the existing one (OAuth users without one may set one). */
    public void updatePassword(UUID id, String currentPassword, String newPassword) {
        if (newPassword == null || newPassword.length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "New password must be at least 8 characters.");
        }
        User user = getUser(id).orElseThrow(() -> new ResourceNotFound("User not found with id: " + id));
        String stored = user.getPassword();
        boolean oauthOnly = stored != null && stored.startsWith(OAUTH_PASSWORD_PREFIX);
        if (!oauthOnly) {
            if (currentPassword == null || stored == null || !passwordEncoder.matches(currentPassword, stored)) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Current password is incorrect.");
            }
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        saveUser(user);
    }

    /** Matches a verified Supabase OAuth account by email or creates it once a valid 5-digit ZIP is supplied. */
    public OAuthUserResult findOrCreateOAuthUser(SupabaseAuthService.SupabaseIdentity identity, String zipcode) {
        Optional<User> existing = userRepository.findByEmail(identity.email());
        if (existing.isPresent()) {
            return new OAuthUserResult(existing.get(), false);
        }
        String cleanZip = zipcode == null ? "" : zipcode.trim();
        if (!cleanZip.matches("\\d{5}")) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "ZIP_REQUIRED");
        }
        Climate climate = climateService.createClimate(cleanZip);
        User created = User.builder()
                .firstName(identity.firstName())
                .lastName(identity.lastName())
                .email(identity.email())
                .zipcode(cleanZip)
                .password(OAUTH_PASSWORD_PREFIX + passwordEncoder.encode(UUID.randomUUID().toString()))
                .climate(climate)
                .build();
        return new OAuthUserResult(saveUser(created), true);
    }
}
