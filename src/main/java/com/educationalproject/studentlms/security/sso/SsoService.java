package com.educationalproject.studentlms.security.sso;

import com.educationalproject.studentlms.dto.LoginResponse;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.UserRepository;
import com.educationalproject.studentlms.security.JwtService;
import com.educationalproject.studentlms.service.AuditService;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static com.educationalproject.studentlms.service.AuditService.event;

/**
 * After Microsoft has confirmed who someone is (Spring Security checks the token's signature, issuer, audience and
 * nonce), this decides which LMS account that is. Only existing, active accounts get in: a Microsoft sign-in never
 * creates an account. The first time, the account is matched by email and Microsoft's permanent id ("oid") is
 * saved; from then on that id is used, even if the email changes.
 */
@Service
public class SsoService {

    /** Why a sign-in was refused; the web app explains each. */
    public enum Refusal { OTHER_TENANT, NO_ACCOUNT, DEACTIVATED, LINKED_ELSEWHERE, INCOMPLETE }

    /** Either a user id (signed in) or a refusal. */
    public record Outcome(Integer userId, Refusal refusal) {
        static Outcome ok(Integer id) {
            return new Outcome(id, null);
        }

        static Outcome refused(Refusal r) {
            return new Outcome(null, r);
        }
    }

    private final UserRepository users;
    private final SsoSettings settings;
    private final ExchangeCodes codes;
    private final JwtService jwt;
    private final AuditService audit;

    public SsoService(UserRepository users, SsoSettings settings, ExchangeCodes codes, JwtService jwt, AuditService audit) {
        this.users = users;
        this.settings = settings;
        this.codes = codes;
        this.jwt = jwt;
        this.audit = audit;
    }

    /** The claims of Microsoft's ID token: tid (tenant), oid (the person), email or preferred_username. */
    @Transactional
    public Outcome signIn(Map<String, Object> claims) {
        String tenant = text(claims.get("tid"));
        String oid = text(claims.get("oid"));
        if (tenant == null || !tenant.equalsIgnoreCase(settings.tenantId())) {
            return Outcome.refused(Refusal.OTHER_TENANT);
        }
        if (oid == null) {
            return Outcome.refused(Refusal.INCOMPLETE);
        }
        Optional<User> linked = users.findByExternalId(oid);
        if (linked.isPresent()) {
            return admit(linked.get());
        }
        String email = Optional.ofNullable(text(claims.get("email"))).orElse(text(claims.get("preferred_username")));
        if (email == null) {
            return Outcome.refused(Refusal.INCOMPLETE);
        }
        Optional<User> byEmail = users.findByEmail(email.toLowerCase(Locale.ROOT));
        if (byEmail.isEmpty()) {
            return Outcome.refused(Refusal.NO_ACCOUNT);
        }
        User user = byEmail.get();
        if (user.getExternalId() != null) {
            // This account already belongs to a different Microsoft account.
            return Outcome.refused(Refusal.LINKED_ELSEWHERE);
        }
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            return Outcome.refused(Refusal.DEACTIVATED);
        }
        user.setExternalId(oid);
        users.save(user);
        asUser(user, () -> audit.record(event("SSO_LOGIN_LINKED", "user", user.getId()).subject(user)));
        return admit(user);
    }

    private Outcome admit(User user) {
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            return Outcome.refused(Refusal.DEACTIVATED);
        }
        // A student or teacher waiting to choose a password has none that works yet (only a one-time code):
        // with Microsoft they do not need one. Admins keep the forced change, which may protect a default password.
        if (user.isMustChangePassword() && user.getRole() != User.Role.ADMIN) {
            user.setMustChangePassword(false);
            users.save(user);
        }
        return Outcome.ok(user.getId());
    }

    /** A single-use code for the web app to trade for a login token. */
    public String exchangeCodeFor(Integer userId) {
        return codes.issue(userId);
    }

    /** Trades a code from a Microsoft sign-in for a login token, once. */
    @Transactional(readOnly = true)
    public LoginResponse exchange(String code) {
        Integer userId = codes.redeem(code);
        User user = userId == null ? null : users.findById(userId).orElse(null);
        if (user == null) {
            throw new IllegalArgumentException("This sign-in link has expired or was already used. Sign in again.");
        }
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new SecurityException("This account is deactivated");
        }
        String token = jwt.generateToken(user.getEmail(), user.getRole().name(), user.getPasswordChangedAt());
        return new LoginResponse(token, user.getEmail(), user.getRole().name(), user.isMustChangePassword());
    }

    /** The audit log records the person as the actor of their own linking. */
    private static void asUser(User user, Runnable r) {
        SecurityContext previous = SecurityContextHolder.getContext();
        SecurityContext ctx = new SecurityContextImpl(new UsernamePasswordAuthenticationToken(user.getEmail(), null, List.of()));
        SecurityContextHolder.setContext(ctx);
        try {
            r.run();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    private static String text(Object o) {
        return o == null || o.toString().isBlank() ? null : o.toString().strip();
    }
}
