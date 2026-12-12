package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.LoginRequest;
import com.educationalproject.studentlms.dto.LoginResponse;
import com.educationalproject.studentlms.security.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * Log in with a password, or with a one-time code from an admin (then mustChangePassword is true).
     * 400 for a wrong email or password, 403 for a deactivated account, 429 after too many failures.
     * The IP address is the direct caller's: behind a proxy, configure forwarded headers so it is the client's.
     */
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@RequestBody LoginRequest request, HttpServletRequest http) {
        return ResponseEntity.ok(authService.login(request.getEmail(), request.getPassword(), http.getRemoteAddr()));
    }
}
