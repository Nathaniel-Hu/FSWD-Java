package com.nathanielhu.fswd.limits;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class AttemptLimiterTests {

    // A clock that only moves when a test says so
    private static class TestClock extends Clock {

        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private final TestClock clock = new TestClock();
    private final AttemptLimiter limiter = new AttemptLimiter(5, Duration.ofMinutes(15), clock);

    private void makeAttempts(int count, String ipAddress) {
        for (int i = 0; i < count; i++) {
            assertThat(limiter.tryAttempt(ipAddress)).isTrue();
        }
    }

    @Test
    void theSixthAttemptIsRefusedButOtherVisitorsAreNotAffected() {
        makeAttempts(5, "1.1.1.1");

        assertThat(limiter.tryAttempt("1.1.1.1")).isFalse();
        assertThat(limiter.waitMinutes("1.1.1.1")).isEqualTo(15);
        assertThat(limiter.tryAttempt("2.2.2.2")).isTrue();
        assertThat(limiter.waitMinutes("2.2.2.2")).isNull();
    }

    @Test
    void eachAttemptStopsCountingAfterThePeriodAndRefusedOnesNeverCount() {
        makeAttempts(1, "1.1.1.1");
        clock.advance(Duration.ofMinutes(10));
        makeAttempts(4, "1.1.1.1");
        assertThat(limiter.tryAttempt("1.1.1.1")).isFalse();
        assertThat(limiter.waitTime("1.1.1.1")).isEqualTo(Duration.ofMinutes(5));

        clock.advance(Duration.ofMinutes(5));
        makeAttempts(1, "1.1.1.1"); // Only the first one is 15 minutes ago
        assertThat(limiter.tryAttempt("1.1.1.1")).isFalse();

        clock.advance(Duration.ofMinutes(15));
        makeAttempts(5, "1.1.1.1");
    }

    @Test
    void givingBackAnAttemptOnlyUndoesThatOne() {
        makeAttempts(4, "1.1.1.1");
        for (int i = 0; i < 10; i++) {
            makeAttempts(1, "1.1.1.1");
            limiter.giveBack("1.1.1.1");
        }
        makeAttempts(1, "1.1.1.1");
        assertThat(limiter.tryAttempt("1.1.1.1")).isFalse();
    }

    @Test
    void waitMinutesAreRoundedUp() {
        makeAttempts(5, "1.1.1.1");
        clock.advance(Duration.ofSeconds(14 * 60 + 59));
        assertThat(limiter.waitMinutes("1.1.1.1")).isEqualTo(1);
    }

    @Test
    void ipv6AddressesFromTheSameBlockAreOneVisitor() {
        makeAttempts(3, "2001:db8:1:2::1");
        makeAttempts(2, "2001:db8:1:2:aaaa:bbbb:cccc:dddd");
        assertThat(limiter.tryAttempt("2001:0db8:0001:0002::ffff")).isFalse();
        assertThat(limiter.tryAttempt("2001:db8:1:3::1")).isTrue();
    }

    @Test
    void attemptsAtTheSameMomentCannotExceedTheLimit() {
        AtomicInteger allowed = new AtomicInteger();
        try (var executor = Executors.newFixedThreadPool(20)) {
            for (int i = 0; i < 200; i++) {
                executor.submit(() -> {
                    if (limiter.tryAttempt("1.1.1.1")) {
                        allowed.incrementAndGet();
                    }
                });
            }
        }
        assertThat(allowed).hasValue(5);
    }
}
