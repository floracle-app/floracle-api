package com.floracle.floracleapi.controller;

import com.floracle.floracleapi.dto.ClimateDto;
import com.floracle.floracleapi.dto.CreateUserDto;
import com.floracle.floracleapi.dto.LoginRequest;
import com.floracle.floracleapi.dto.UserResponseDto;
import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.repository.ZoneRepository;
import com.floracle.floracleapi.service.ClimateService;
import com.floracle.floracleapi.service.UserService;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping(path = "/api/users")
public class UserController {
    private static final Logger logger = LoggerFactory.getLogger(UserController.class);
    private final UserService userService;
    private final ClimateService climateService;
    private final ZoneRepository zoneRepository;

    @Autowired
    public UserController(UserService userService,ClimateService climateService,ZoneRepository zoneRepository){
        this.userService = userService;
        this.climateService = climateService;
        this.zoneRepository = zoneRepository;
    }


    @PostMapping("/create")
    public UserResponseDto createUser(@RequestBody CreateUserDto userDto){
        User user = userService.createUser(userDto);
        logger.info("Creating new user: {}",  user.getFirstName());
        return UserResponseDto.builder()
                .id(user.getId().toString())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .email(user.getEmail())
                .zipcode(user.getZipcode())
                .tempUnit(user.getTempUnit())
                .climate(climateService.getClimateDto(user.getClimate()))
                .build();

    }
    @GetMapping("/{id}")
    public UserResponseDto getUser(@PathVariable String id){
        UUID userId = UUID.fromString(id);
        User user = userService.getUser(userId).orElseThrow(() -> new ResourceNotFound("User not found with id: " + id));
        return UserResponseDto.builder()
                .id(user.getId().toString())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .email(user.getEmail())
                .zipcode(user.getZipcode())
                .tempUnit(user.getTempUnit())
                .climate(climateService.getClimateDto(user.getClimate()))
                .build();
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
        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new ResourceNotFound("Invalid credentials");
        }

        return UserResponseDto.builder()
                .id(user.getId().toString())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .email(user.getEmail())
                .zipcode(user.getZipcode())
                .tempUnit(user.getTempUnit())
                .climate(climateService.getClimateDto(user.getClimate()))
                .build();
    }
}