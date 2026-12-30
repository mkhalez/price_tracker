package com.mkhalez.pricetracker.clients;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BinanceRateLimiterTest {
    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");
    private static final Duration FALLBACK = Duration.ofSeconds(60);

    @Mock
    private Clock clock;

    private BinanceRateLimiter rateLimiter;

    @BeforeEach
    void setUp() {
        rateLimiter = new BinanceRateLimiter(clock);
    }

    @Test
    void blocksUntilRetryAfterSecondsElapsed() {
        when(clock.instant()).thenReturn(NOW);

        rateLimiter.blockForRetryAfter("30", FALLBACK);

        assertThat(rateLimiter.getBlockedUntil()).isEqualTo(NOW.plusSeconds(30));
        assertThat(rateLimiter.isBlocked()).isTrue();

        when(clock.instant()).thenReturn(NOW.plusSeconds(30));
        assertThat(rateLimiter.isBlocked()).isFalse();
    }

    @Test
    void blocksFallbackDurationWhenRetryAfterMissingOrInvalid() {
        when(clock.instant()).thenReturn(NOW);

        rateLimiter.blockForRetryAfter(null, FALLBACK);

        assertThat(rateLimiter.getBlockedUntil()).isEqualTo(NOW.plus(FALLBACK));

        rateLimiter.blockForRetryAfter("invalid", FALLBACK);

        assertThat(rateLimiter.getBlockedUntil()).isEqualTo(NOW.plus(FALLBACK));
    }

    @Test
    void blocksHttpDateRetryAfter() {
        when(clock.instant()).thenReturn(NOW);

        rateLimiter.blockForRetryAfter("Wed, 30 Dec 2026 12:02:00 GMT", FALLBACK);

        assertThat(rateLimiter.getBlockedUntil()).isEqualTo(NOW.plusSeconds(120));
    }

    @Test
    void doesNotShortenExistingBlock() {
        when(clock.instant()).thenReturn(NOW);

        rateLimiter.blockFor(Duration.ofSeconds(120));
        rateLimiter.blockForRetryAfter("10", FALLBACK);

        assertThat(rateLimiter.getBlockedUntil()).isEqualTo(NOW.plusSeconds(120));
    }
}
