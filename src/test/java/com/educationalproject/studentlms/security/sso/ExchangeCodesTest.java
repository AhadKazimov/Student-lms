package com.educationalproject.studentlms.security.sso;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExchangeCodesTest {

    /** A clock the test moves forward. */
    static class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-12T10:00:00Z");

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Test
    void aCodeWorksOnceAndOnlyWithinAMinute() {
        TestClock clock = new TestClock();
        ExchangeCodes codes = new ExchangeCodes(clock);
        String a = codes.issue(7);
        String b = codes.issue(8);
        assertThat(a).isNotEqualTo(b).hasSizeGreaterThanOrEqualTo(43);

        assertThat(codes.redeem(a)).isEqualTo(7);
        assertThat(codes.redeem(a)).as("used").isNull();

        clock.now = clock.now.plusSeconds(60);
        assertThat(codes.redeem(b)).as("expired").isNull();
        assertThat(codes.redeem(null)).isNull();
        assertThat(codes.redeem("made-up")).isNull();
    }

    @Test
    void settingsRefuseHalfAConfigurationAndKeepPasswordsWithoutMicrosoft() {
        assertThatThrownBy(() -> new SsoSettings(true, "t", "", "s", "everyone"))
                .hasMessageContaining("needs app.sso.tenant-id, app.sso.client-id and app.sso.client-secret");
        assertThatThrownBy(() -> new SsoSettings(false, "", "", "", "nobody"))
                .hasMessageContaining("must be everyone or admins");
        assertThat(new SsoSettings(false, "", "", "", "admins").passwordsForAdminsOnly()).isFalse();
        assertThat(new SsoSettings(true, "t", "c", "s", "admins").passwordsForAdminsOnly()).isTrue();
        assertThat(new SsoSettings(true, "t", "c", "s", "everyone").issuer())
                .isEqualTo("https://login.microsoftonline.com/t/v2.0");
    }
}
