package com.educationalproject.studentlms.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginAttemptLimiterTest {

    /** A clock the test moves forward. */
    static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-12T10:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
        void advance(Duration d) { now = now.plus(d); }
    }

    final TestClock clock = new TestClock();
    final LoginAttemptLimiter limiter = new LoginAttemptLimiter(clock, 5, 50, 15);

    @Test
    void fiveFailuresBlockTheEmailForFifteenMinutes() {
        for (int i = 0; i < 4; i++) limiter.recordFailure("ali@uni.edu", "1.1.1.1");
        assertThatCode(() -> limiter.checkAllowed("ali@uni.edu", "1.1.1.1")).doesNotThrowAnyException();

        limiter.recordFailure("ALI@uni.edu ", "1.1.1.1");
        assertThatThrownBy(() -> limiter.checkAllowed("ali@uni.edu", "2.2.2.2"))
                .isInstanceOf(TooManyAttemptsException.class)
                .satisfies(e -> org.assertj.core.api.Assertions.assertThat(((TooManyAttemptsException) e).retryAfterSeconds()).isEqualTo(900));
        assertThatThrownBy(() -> limiter.checkAllowed("ali@uni.edu", "2.2.2.2")).hasMessage("Too many failed logins. Try again in 15 minutes.");
        assertThatCode(() -> limiter.checkAllowed("bob@uni.edu", "2.2.2.2")).doesNotThrowAnyException();

        clock.advance(Duration.ofMinutes(15));
        assertThatCode(() -> limiter.checkAllowed("ali@uni.edu", "1.1.1.1")).doesNotThrowAnyException();
    }

    @Test
    void failuresOlderThanTheWindowDoNotCount() {
        for (int i = 0; i < 4; i++) limiter.recordFailure("ali@uni.edu", null);
        clock.advance(Duration.ofMinutes(16));
        limiter.recordFailure("ali@uni.edu", null);

        assertThatCode(() -> limiter.checkAllowed("ali@uni.edu", null)).doesNotThrowAnyException();
    }

    @Test
    void aSuccessfulLoginClearsTheCount() {
        for (int i = 0; i < 4; i++) limiter.recordFailure("ali@uni.edu", null);
        limiter.recordSuccess("ali@uni.edu");
        limiter.recordFailure("ali@uni.edu", null);

        assertThatCode(() -> limiter.checkAllowed("ali@uni.edu", null)).doesNotThrowAnyException();
    }

    @Test
    void oneAddressTryingManyEmailsIsBlocked() {
        for (int i = 0; i < 50; i++) limiter.recordFailure("user" + i + "@uni.edu", "6.6.6.6");

        assertThatThrownBy(() -> limiter.checkAllowed("someone-new@uni.edu", "6.6.6.6"))
                .isInstanceOf(TooManyAttemptsException.class);
        assertThatCode(() -> limiter.checkAllowed("someone-new@uni.edu", "7.7.7.7")).doesNotThrowAnyException();
    }

    @Test
    void theWaitIsRoundedUpOnlyOnce() {
        org.assertj.core.api.Assertions.assertThat(LoginAttemptLimiter.ceilSeconds(Duration.ofMinutes(15))).isEqualTo(900);
        org.assertj.core.api.Assertions.assertThat(LoginAttemptLimiter.ceilSeconds(Duration.ofMillis(899_200))).isEqualTo(900);
        org.assertj.core.api.Assertions.assertThat(new TooManyAttemptsException(900).getMessage())
                .isEqualTo("Too many failed logins. Try again in 15 minutes.");
    }
}
