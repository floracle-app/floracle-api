package com.floracle.floracleapi.service;

import com.floracle.floracleapi.dto.CreateUserDto;
import com.floracle.floracleapi.model.Climate;
import com.floracle.floracleapi.model.User;
import com.floracle.floracleapi.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class UserService {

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
}
