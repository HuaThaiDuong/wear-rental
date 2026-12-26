package com.rentwear.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RateLimiterTest {
    private static final Instant NOW = Instant.parse("2026-12-26T03:00:00Z");
    private static final SecurityProperties.Limit TWO_PER_MINUTE = new SecurityProperties.Limit(2, Duration.ofMinutes(1));

    private final Clock clock = mock();
    private final RateLimiter limiter = new RateLimiter(clock);

    @BeforeEach
    void start() {
        at(0);
    }

    private void at(long seconds) {
        given(clock.instant()).willReturn(NOW.plusSeconds(seconds));
    }

    private long acquire(String key) {
        return limiter.acquire(key, TWO_PER_MINUTE);
    }

    @Test
    void overLimit_waitsUntilWindowEnds_otherKeysUnaffected() {
        assertThat(acquire("a")).isZero();
        at(10);
        assertThat(acquire("a")).isZero();
        assertThat(acquire("a")).isEqualTo(50);
        assertThat(acquire("b")).isZero();
        // Bị từ chối không làm cửa sổ dài thêm
        at(59);
        assertThat(acquire("a")).isEqualTo(1);
        at(60);
        assertThat(acquire("a")).isZero();
    }

    @Test
    void sameKeyAtOnce_letsExactlyTheLimitThrough() {
        assertThat(IntStream.range(0, 200).parallel().filter(i -> acquire("a") == 0).count()).isEqualTo(2);
    }

    @Test
    void full_ignoresNewKeys_stillCountsKnownOnes_andReusesExpiredSpace() {
        IntStream.range(0, RateLimiter.MAX_KEYS).forEach(i -> acquire("ip" + i));

        assertThat(IntStream.range(0, 5).mapToLong(i -> acquire("moi"))).containsOnly(0L);
        assertThat(acquire("ip0")).isZero();
        assertThat(acquire("ip0")).isEqualTo(60);

        at(60);
        assertThat(IntStream.range(0, 3).mapToLong(i -> acquire("moi"))).containsExactly(0L, 0L, 60L);
    }
}
