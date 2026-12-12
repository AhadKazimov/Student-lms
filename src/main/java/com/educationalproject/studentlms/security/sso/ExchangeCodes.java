package com.educationalproject.studentlms.security.sso;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Short-lived, single-use codes handed to the web app after a Microsoft sign-in, so the login token itself
 * never appears in an address (browser history, server logs). Kept in memory: fine for one server, and a
 * restart only means signing in again.
 */
@Component
public class ExchangeCodes {

    static final Duration VALID_FOR = Duration.ofSeconds(60);

    private record Pending(Integer userId, Instant expiresAt) {
    }

    private final SecureRandom random = new SecureRandom();
    private final Map<String, Pending> pending = new ConcurrentHashMap<>();
    private final Clock clock;

    public ExchangeCodes(Clock clock) {
        this.clock = clock;
    }

    public String issue(Integer userId) {
        Instant now = clock.instant();
        pending.values().removeIf(p -> !now.isBefore(p.expiresAt()));
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        pending.put(code, new Pending(userId, now.plus(VALID_FOR)));
        return code;
    }

    /** The user the code was issued for, once; null if the code is unknown, used or expired. */
    public Integer redeem(String code) {
        if (code == null) {
            return null;
        }
        Pending p = pending.remove(code);
        return p == null || !clock.instant().isBefore(p.expiresAt()) ? null : p.userId();
    }
}
