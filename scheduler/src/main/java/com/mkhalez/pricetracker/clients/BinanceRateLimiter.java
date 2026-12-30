package com.mkhalez.pricetracker.clients;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

@Component
public class BinanceRateLimiter {
    private final Clock clock;
    private final RetryAfterParser retryAfterParser;
    private final AtomicReference<Instant> blockedUntil = new AtomicReference<>(Instant.MIN);

    public BinanceRateLimiter(Clock clock, RetryAfterParser retryAfterParser) {
        this.clock = clock;
        this.retryAfterParser = retryAfterParser;
    }

    public boolean isBlocked() {
        return clock.instant().isBefore(blockedUntil.get());
    }

    public void blockFor(Duration duration) {
        Instant candidate = clock.instant().plus(duration);
        extendBlock(candidate);
    }

    public void blockForRetryAfter(String retryAfterHeader, Duration fallback) {
        Instant now = clock.instant();
        Duration delay = retryAfterParser.parse(retryAfterHeader).orElse(fallback);
        extendBlock(now.plus(delay));
    }

    public Instant getBlockedUntil() {
        return blockedUntil.get();
    }

    private void extendBlock(Instant candidate) {
        blockedUntil.updateAndGet(current -> candidate.isAfter(current) ? candidate : current);
    }
}
