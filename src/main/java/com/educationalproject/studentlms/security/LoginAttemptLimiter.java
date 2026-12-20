package com.educationalproject.studentlms.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Slows down password guessing. After too many failed logins within the window, for one email or from one
 * IP address, that email or address is blocked for the length of the window. A successful login clears the email.
 * Counters live in this server's memory: if the app ever runs on several servers, move them to a shared store
 * (the database or Redis), or each server counts on its own.
 */
@Component
public class LoginAttemptLimiter {

    private static final int CLEANUP_ABOVE = 10_000;

    private final Clock clock;
    private final int maxPerEmail;
    private final int maxPerIp;
    private final Duration window;
    private final Map<String, Counter> counters = new ConcurrentHashMap<>();

    public LoginAttemptLimiter(Clock clock,
                               @Value("${app.login.max-failures-per-email:5}") int maxPerEmail,
                               @Value("${app.login.max-failures-per-ip:50}") int maxPerIp,
                               @Value("${app.login.window-minutes:15}") int windowMinutes) {
        this.clock = clock;
        this.maxPerEmail = maxPerEmail;
        this.maxPerIp = maxPerIp;
        this.window = Duration.ofMinutes(windowMinutes);
    }

    /** Throws TooManyAttemptsException while the email or the address is blocked. */
    public void checkAllowed(String email, String ip) {
        Instant now = clock.instant();
        long wait = Math.max(blockedFor(emailKey(email), now), blockedFor(ipKey(ip), now));
        if (wait > 0) {
            throw new TooManyAttemptsException(wait);
        }
    }

    public void recordFailure(String email, String ip) {
        Instant now = clock.instant();
        fail(emailKey(email), maxPerEmail, now);
        if (ip != null) fail(ipKey(ip), maxPerIp, now);
        if (counters.size() > CLEANUP_ABOVE) {
            counters.entrySet().removeIf(e -> e.getValue().idle(now, window));
        }
    }

    public void recordSuccess(String email) {
        counters.remove(emailKey(email));
    }

    private long blockedFor(String key, Instant now) {
        Counter c = key == null ? null : counters.get(key);
        if (c == null) return 0;
        synchronized (c) {
            return c.blockedUntil == null || !now.isBefore(c.blockedUntil) ? 0
                    : ceilSeconds(Duration.between(now, c.blockedUntil));
        }
    }

    /** Whole seconds, rounded up: 900.0 s stays 900 (shown as 15 minutes), 899.2 s becomes 900. */
    static long ceilSeconds(Duration d) {
        return d.toSeconds() + (d.toNanosPart() > 0 ? 1 : 0);
    }

    private void fail(String key, int max, Instant now) {
        Counter c = counters.computeIfAbsent(key, k -> new Counter());
        synchronized (c) {
            while (!c.failures.isEmpty() && !c.failures.peekFirst().isAfter(now.minus(window))) {
                c.failures.pollFirst();
            }
            c.failures.addLast(now);
            if (c.failures.size() >= max) {
                c.blockedUntil = now.plus(window);
                c.failures.clear();
            }
        }
    }

    private static String emailKey(String email) {
        return email == null ? null : "e:" + email.strip().toLowerCase();
    }

    private static String ipKey(String ip) {
        return ip == null ? null : "i:" + ip;
    }

    private static final class Counter {
        final Deque<Instant> failures = new ArrayDeque<>();
        Instant blockedUntil;

        synchronized boolean idle(Instant now, Duration window) {
            boolean blocked = blockedUntil != null && now.isBefore(blockedUntil);
            boolean recent = !failures.isEmpty() && failures.peekLast().isAfter(now.minus(window));
            return !blocked && !recent;
        }
    }
}
