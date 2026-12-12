package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.security.sso.SsoService;
import com.educationalproject.studentlms.security.sso.SsoSettings;
import org.springframework.web.bind.annotation.GetMapping;
import java.util.Map;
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
    private final SsoService sso;
    private final SsoSettings ssoSettings;

    public AuthController(AuthService authService, SsoService sso, SsoSettings ssoSettings) {
        this.authService = authService;
        this.sso = sso;
        this.ssoSettings = ssoSettings;
    }

    /** Whether "Sign in with Microsoft" is offered; it starts at /oauth2/authorization/microsoft. */
    @GetMapping("/sso")
    public Map<String, Object> ssoInfo() {
        return Map.of("enabled", ssoSettings.enabled(), "passwordsForAdminsOnly", ssoSettings.passwordsForAdminsOnly());
    }

    /** Trades the single-use code from a Microsoft sign-in (valid for a minute) for a login token. */
    @PostMapping("/sso/exchange")
    public LoginResponse exchange(@RequestBody Map<String, String> body) {
        return sso.exchange(body == null ? null : body.get("code"));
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
