package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.ChangePasswordRequest;
import com.educationalproject.studentlms.dto.OneTimeCodeResponse;
import com.educationalproject.studentlms.dto.UserAccountResponse;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.UserRepository;
import com.educationalproject.studentlms.security.JwtService;
import com.educationalproject.studentlms.security.OneTimeCodes;
import com.educationalproject.studentlms.util.InputValidation;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.educationalproject.studentlms.mail.Notifications;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;

import static com.educationalproject.studentlms.service.AuditService.event;

/** Passwords, one-time codes and account activation. */
@Service
public class AccountService {

    /** How long a one-time code works. */
    public static final Duration CODE_VALID_FOR = Duration.ofHours(24);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;
    private final OneTimeCodes codes;
    private final JwtService jwtService;
    private final Clock clock;
    private final Notifications notifications;

    public AccountService(UserRepository userRepository, PasswordEncoder passwordEncoder, AuditService audit,
                          OneTimeCodes codes, JwtService jwtService, Clock clock, Notifications notifications) {
        this.notifications = notifications;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.codes = codes;
        this.jwtService = jwtService;
        this.clock = clock;
    }

    /** The language the user picked in the LMS (en, az or ru); their emails are written in it. */
    @Transactional
    public String setLanguage(String email, String language) {
        String lang = language == null ? "" : language.trim().toLowerCase(java.util.Locale.ROOT);
        if (!com.educationalproject.studentlms.util.ServerMessages.LANGUAGES.contains(lang)) {
            throw new IllegalArgumentException("language must be one of en, az, ru");
        }
        User user = userByEmail(email);
        user.setLanguage(lang);
        userRepository.save(user);
        return lang;
    }

    /**
     * A new login token for the logged-in user, valid for the full time again ("Stay logged in"). The security
     * filter has already checked the current token: the account is active, the password has not changed since,
     * and no new password is waiting to be chosen. Other sessions are not affected.
     */
    @Transactional(readOnly = true)
    public String renewSession(String email) {
        User user = userByEmail(email);
        return jwtService.generateToken(user.getEmail(), user.getRole().name(), user.getPasswordChangedAt());
    }

    /**
     * Any logged-in user changes their own password; the current one must be given (after logging in with a
     * one-time code, that is not needed). Every other session ends; the returned token keeps this one going.
     */
    @Transactional
    public String changeOwnPassword(String email, ChangePasswordRequest request) {
        User user = userByEmail(email);
        String newPassword = InputValidation.requireNewPassword(request.getNewPassword(), "newPassword", user.getEmail());

        if (!user.isMustChangePassword()) {
            InputValidation.requireValue(request.getCurrentPassword(), "currentPassword");
            if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
                throw new IllegalArgumentException("Current password is incorrect");
            }
        }
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException("newPassword must be different from the current password");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(false);
        user.setPasswordChangedAt(nextChangeTime(user));
        userRepository.save(user);
        audit.record(event("PASSWORD_CHANGED", "user", user.getId()).subject(user));
        return jwtService.generateToken(user.getEmail(), user.getRole().name(), user.getPasswordChangedAt());
    }

    /**
     * The admin issues a one-time login code, for a new account or someone who forgot their password.
     * The old password stops working and every session of that account ends. The code is returned once.
     */
    @Transactional
    public OneTimeCodeResponse issueCode(Integer userId) {
        return issueCode(userId, false);
    }

    /** As issueCode(userId); with email, the code is also sent to the user (when email is set up). */
    @Transactional
    public OneTimeCodeResponse issueCode(Integer userId, boolean email) {
        return issueCode(userById(userId), "RESET_CODE_ISSUED", email);
    }

    /** As above, by a logged-in admin or registrar; a registrar may do it for students and teachers only. */
    @Transactional
    public OneTimeCodeResponse issueCode(String actorEmail, Integer userId, boolean email) {
        User user = userById(userId);
        requireMayManage(actorEmail, user);
        return issueCode(user, "RESET_CODE_ISSUED", email);
    }

    /**
     * A registrar manages student and teacher accounts only: the accounts of admins and other registrars, which can
     * see more than they can, stay with the admins.
     */
    private void requireMayManage(String actorEmail, User target) {
        User actor = userRepository.findByEmail(actorEmail).orElse(null);
        if (actor != null && actor.getRole() == User.Role.REGISTRAR
                && (target.getRole() == User.Role.ADMIN || target.getRole() == User.Role.REGISTRAR)) {
            throw new SecurityException("Only an admin can manage admin and registrar accounts");
        }
    }

    /** Ends every session of this account: tokens issued before now are refused. The caller saves the user. */
    void endSessions(User user) {
        user.setPasswordChangedAt(nextChangeTime(user));
    }

    /**
     * Now, in whole seconds (the column has no fractions), but always later than the previous change: tokens
     * are tied to this value, so two changes within one second must still get different values.
     */
    private LocalDateTime nextChangeTime(User user) {
        LocalDateTime now = LocalDateTime.now(clock).withNano(0);
        LocalDateTime previous = user.getPasswordChangedAt();
        return previous != null && !now.isAfter(previous) ? previous.plusSeconds(1) : now;
    }

    /** Gives the user a fresh one-time code; also used when an account is created (auditAction null: not logged). */
    @Transactional
    public OneTimeCodeResponse issueCode(User user, String auditAction) {
        return issueCode(user, auditAction, false);
    }

    /** As issueCode(user, auditAction); with email, the code is also queued as an email to the user. */
    @Transactional
    public OneTimeCodeResponse issueCode(User user, String auditAction, boolean email) {
        String code = codes.generate();
        apply(user, codes.hash(code), codes.unusablePasswordHash());
        // The code itself is never logged.
        if (auditAction != null) {
            audit.record(event(auditAction, "user", user.getId()).subject(user)
                    .with("expiresAt", user.getResetCodeExpiresAt().toString()));
        }
        boolean emailed = email && notifications.sendCode(user, code, user.getResetCodeExpiresAt());
        return new OneTimeCodeResponse(user.getId(), user.getEmail(), code, user.getResetCodeExpiresAt(), emailed);
    }

    /**
     * Codes for many new accounts at once (the CSV import). Each needs two slow BCrypt hashes, so those are worked
     * out in parallel first; the accounts are then updated here, in the caller's transaction. Not logged one by one.
     */
    @Transactional
    public java.util.List<OneTimeCodeResponse> issueCodes(java.util.List<User> users) {
        return issueCodes(users, false);
    }

    /** As issueCodes(users); with email, each code is also queued as an email to its user. */
    @Transactional
    public java.util.List<OneTimeCodeResponse> issueCodes(java.util.List<User> users, boolean email) {
        record Prepared(String code, String codeHash, String passwordHash) {
        }
        java.util.List<Prepared> prepared = users.parallelStream().map(u -> {
            String code = codes.generate();
            return new Prepared(code, codes.hash(code), codes.unusablePasswordHash());
        }).toList();
        java.util.List<OneTimeCodeResponse> issued = new java.util.ArrayList<>();
        for (int i = 0; i < users.size(); i++) {
            User user = users.get(i);
            Prepared p = prepared.get(i);
            apply(user, p.codeHash(), p.passwordHash());
            boolean emailed = email && notifications.sendCode(user, p.code(), user.getResetCodeExpiresAt());
            issued.add(new OneTimeCodeResponse(user.getId(), user.getEmail(), p.code(), user.getResetCodeExpiresAt(), emailed));
        }
        return issued;
    }

    private void apply(User user, String codeHash, String passwordHash) {
        LocalDateTime now = LocalDateTime.now(clock).withNano(0);
        user.setResetCodeHash(codeHash);
        user.setResetCodeExpiresAt(now.plus(CODE_VALID_FOR));
        user.setPasswordHash(passwordHash);
        user.setMustChangePassword(true);
        user.setPasswordChangedAt(nextChangeTime(user));
        userRepository.save(user);
    }

    /**
     * Turns a login on or off. A deactivated user cannot log in, and their existing tokens stop working.
     * Admins cannot deactivate themselves, so there is always someone left who can undo it.
     */
    @Transactional
    public UserAccountResponse setActive(String adminEmail, Integer userId, boolean active) {
        User user = userById(userId);
        if (!active && user.getEmail().equalsIgnoreCase(adminEmail)) {
            throw new IllegalStateException("You cannot deactivate your own account");
        }
        requireMayManage(adminEmail, user);
        boolean was = Boolean.TRUE.equals(user.getIsActive());
        user.setIsActive(active);
        if (was && !active) {
            endSessions(user); // for good: they must not come back to life if the account is activated again
        }
        user = userRepository.save(user);
        if (was != active) {
            audit.record(event(active ? "ACCOUNT_ACTIVATED" : "ACCOUNT_DEACTIVATED", "user", user.getId()).subject(user));
        }
        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public UserAccountResponse getAccount(Integer userId) {
        return toResponse(userById(userId));
    }

    private User userByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
    }

    private User userById(Integer id) {
        InputValidation.requireValue(id, "userId");
        return userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + id));
    }

    static UserAccountResponse toResponse(User user) {
        UserAccountResponse r = new UserAccountResponse();
        r.setId(user.getId());
        r.setFirstName(user.getFirstName());
        r.setLastName(user.getLastName());
        r.setEmail(user.getEmail());
        r.setRole(user.getRole() == null ? null : user.getRole().name());
        r.setActive(Boolean.TRUE.equals(user.getIsActive()));
        return r;
    }
}
