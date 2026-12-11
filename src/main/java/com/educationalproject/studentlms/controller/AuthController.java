package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.LoginRequest;
import com.educationalproject.studentlms.dto.LoginResponse;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.UserRepository;
import com.educationalproject.studentlms.security.JwtService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthController(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@RequestBody LoginRequest request) {
        if (request.getEmail() == null || request.getPassword() == null) {
            throw new IllegalArgumentException("Invalid email or password");
        }
        User user = userRepository.findByEmail(request.getEmail().strip())
                .orElseThrow(() -> new IllegalArgumentException("Invalid email or password"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid email or password");
        }
        // Checked after the password, so this does not reveal which emails exist
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new SecurityException("This account is deactivated");
        }

        String token = jwtService.generateToken(user.getEmail(), user.getRole().name());
        return ResponseEntity.ok(new LoginResponse(token, user.getEmail(), user.getRole().name()));
    }
}