package com.wiremit.transfers.auth;

import com.wiremit.transfers.common.TooManyRequestsException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RateLimiterTest {

    /** A clock the test can move forward. */
    static class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-08T10:00:00Z");

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    final TestClock clock = new TestClock();
    final RateLimiter limiter = new RateLimiter(3, Duration.ofMinutes(15), clock);

    @Test
    void allowsUpToTheLimitThenRefusesWithTheTimeLeft() {
        for (int i = 0; i < 3; i++) {
            limiter.check("key");
        }
        clock.now = clock.now.plusSeconds(60);

        assertThatThrownBy(() -> limiter.check("key"))
                .isInstanceOf(TooManyRequestsException.class)
                .extracting("retryAfterSeconds").isEqualTo(14L * 60);
    }

    @Test
    void aNewWindowStartsWhenTheOldOneEnds() {
        for (int i = 0; i < 3; i++) {
            limiter.check("key");
        }
        clock.now = clock.now.plus(Duration.ofMinutes(15));

        assertThatCode(() -> limiter.check("key")).doesNotThrowAnyException();
    }

    @Test
    void keysAreCountedSeparately() {
        for (int i = 0; i < 3; i++) {
            limiter.check("alice");
        }
        assertThatCode(() -> limiter.check("bob")).doesNotThrowAnyException();
    }
}
