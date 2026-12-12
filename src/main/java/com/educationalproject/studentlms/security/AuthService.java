package com.educationalproject.studentlms.security;

import com.educationalproject.studentlms.security.sso.SsoSettings;
import com.educationalproject.studentlms.dto.LoginResponse;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.UserRepository;
import com.educationalproject.studentlms.service.AuditService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

import static com.educationalproject.studentlms.service.AuditService.event;

/**
 * Logging in, with a password or a one-time code from an admin.
 * - Failed attempts are limited per email and per IP address (LoginAttemptLimiter): 429 when blocked.
 * - An unknown email takes as long as a wrong password (a dummy hash is checked), so replies do not reveal
 *   which emails exist. Every failure gets the same message.
 * - A valid one-time code works once: it is cleared, and the user must choose a new password.
 */
@Service
public class AuthService {

    static final String INVALID = "Invalid email or password";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginAttemptLimiter limiter;
    private final OneTimeCodes codes;
    private final AuditService audit;
    private final Clock clock;
    private final SsoSettings sso;
    private final String dummyHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService,
                       LoginAttemptLimiter limiter, OneTimeCodes codes, AuditService audit, Clock clock,
                       SsoSettings sso) {
        this.sso = sso;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.limiter = limiter;
        this.codes = codes;
        this.audit = audit;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-unknown-emails");
    }

    @Transactional
    public LoginResponse login(String emailInput, String password, String ip) {
        if (emailInput == null || emailInput.isBlank() || password == null || password.isEmpty()) {
            throw new IllegalArgumentException(INVALID);
        }
        String email = emailInput.strip();
        limiter.checkAllowed(email, ip);

        Optional<User> found = userRepository.findByEmail(email);
        if (found.isEmpty()) {
            passwordEncoder.matches(password, dummyHash); // same time as a real check
            limiter.recordFailure(email, ip);
            throw new IllegalArgumentException(INVALID);
        }
        User user = found.get();

        boolean byPassword = passwordEncoder.matches(password, user.getPasswordHash());
        boolean byCode = !byPassword && codeMatches(user, password);
        if (!byPassword && !byCode) {
            limiter.recordFailure(email, ip);
            throw new IllegalArgumentException(INVALID);
        }
        // Checked after the password too. A one-time code is not used up by a refused login.
        if (sso.passwordsForAdminsOnly() && user.getRole() != User.Role.ADMIN) {
            throw new SecurityException("Password login is turned off for your account: use Sign in with Microsoft");
        }
        if (byCode) {
            useCode(user);
        }
        // Checked after the password, so this does not reveal which emails exist
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new SecurityException("This account is deactivated");
        }
        limiter.recordSuccess(email);

        String token = jwtService.generateToken(user.getEmail(), user.getRole().name(), user.getPasswordChangedAt());
        return new LoginResponse(token, user.getEmail(), user.getRole().name(), user.isMustChangePassword());
    }

    /** True if the typed text is the user's unexpired one-time code. */
    private boolean codeMatches(User user, String typed) {
        return user.getResetCodeHash() != null && user.getResetCodeExpiresAt() != null
                && LocalDateTime.now(clock).isBefore(user.getResetCodeExpiresAt())
                && codes.matches(typed, user.getResetCodeHash());
    }

    /** Uses the code up: it works once, and the user must then choose a password. */
    private void useCode(User user) {
        user.setResetCodeHash(null);
        user.setResetCodeExpiresAt(null);
        user.setMustChangePassword(true);
        userRepository.save(user);
        audit.record(event("RESET_CODE_USED", "user", user.getId()).subject(user));
    }
}
