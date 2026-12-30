package com.mkhalez.pricetracker.infrastructure.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.mkhalez.pricetracker.clients.BinanceRateLimiter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PriceFetchMetricsTest {
    private static final String SYMBOL = "BNBUSDT";
    private static final Duration FETCH_DURATION = Duration.ofMillis(150);

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
    private final BinanceRateLimiter rateLimiter = mock(BinanceRateLimiter.class);
    private PriceFetchMetrics metrics;

    @BeforeEach
    void setUp() {
        metrics = new PriceFetchMetrics(meterRegistry, rateLimiter);
    }

    @Test
    void recordsFetchResultsAndDuration() {
        metrics.recordFetchSuccess(SYMBOL, FETCH_DURATION);
        metrics.recordFetchFallback(SYMBOL, FETCH_DURATION);
        metrics.recordFetchRateLimited(SYMBOL, FETCH_DURATION);
        metrics.recordFetchError(SYMBOL, FETCH_DURATION);
        metrics.recordFetchSkipped(SYMBOL);

        assertThat(counter("success")).isEqualTo(1.0);
        assertThat(counter("fallback")).isEqualTo(1.0);
        assertThat(counter("rate_limited")).isEqualTo(1.0);
        assertThat(counter("error")).isEqualTo(1.0);
        assertThat(counter("skipped")).isEqualTo(1.0);
        assertThat(meterRegistry
                        .get("price.fetch.duration")
                        .tags("symbol", SYMBOL, "result", "success")
                        .timer()
                        .count())
                .isEqualTo(1);
        assertThat(meterRegistry
                        .get("price.fetch.duration")
                        .tags("symbol", SYMBOL, "result", "success")
                        .timer()
                        .totalTime(java.util.concurrent.TimeUnit.MILLISECONDS))
                .isEqualTo(150.0);
    }

    @Test
    void recordsSaveResults() {
        metrics.recordSaveSuccess(SYMBOL);
        metrics.recordSaveFailure(SYMBOL);

        assertThat(meterRegistry
                        .get("price.save")
                        .tags("symbol", SYMBOL, "result", "success")
                        .counter()
                        .count())
                .isEqualTo(1.0);
        assertThat(meterRegistry
                        .get("price.save")
                        .tags("symbol", SYMBOL, "result", "failure")
                        .counter()
                        .count())
                .isEqualTo(1.0);
    }

    @Test
    void exposesRateLimitActiveGauge() {
        when(rateLimiter.isBlocked()).thenReturn(false);
        assertThat(meterRegistry.get("price.rate.limit.active").gauge().value()).isZero();

        when(rateLimiter.isBlocked()).thenReturn(true);
        assertThat(meterRegistry.get("price.rate.limit.active").gauge().value()).isEqualTo(1.0);
    }

    private double counter(String result) {
        return meterRegistry
                .get("price.fetch")
                .tags("symbol", SYMBOL, "result", result)
                .counter()
                .count();
    }
}
