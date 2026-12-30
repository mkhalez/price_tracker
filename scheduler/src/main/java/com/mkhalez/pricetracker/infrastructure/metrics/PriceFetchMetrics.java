package com.mkhalez.pricetracker.infrastructure.metrics;

import com.mkhalez.pricetracker.clients.BinanceRateLimiter;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import org.springframework.stereotype.Component;

@Component
public class PriceFetchMetrics {
    private static final String FETCH_METRIC = "price.fetch";
    private static final String FETCH_DURATION_METRIC = "price.fetch.duration";
    private static final String SAVE_METRIC = "price.save";
    private static final String RATE_LIMIT_ACTIVE_METRIC = "price.rate.limit.active";
    private static final String SYMBOL_TAG = "symbol";
    private static final String RESULT_TAG = "result";
    private static final String SUCCESS_RESULT = "success";
    private static final String FALLBACK_RESULT = "fallback";
    private static final String RATE_LIMITED_RESULT = "rate_limited";
    private static final String SKIPPED_RESULT = "skipped";
    private static final String ERROR_RESULT = "error";
    private static final String FAILURE_RESULT = "failure";
    private static final String FETCH_DESCRIPTION = "Binance price fetch attempts";
    private static final String FETCH_DURATION_DESCRIPTION = "Binance price fetch duration";
    private static final String SAVE_DESCRIPTION = "Price save attempts";
    private static final String RATE_LIMIT_ACTIVE_DESCRIPTION =
            "Whether Binance rate limiter is currently blocking scheduler polls";
    private static final int ACTIVE = 1;
    private static final int INACTIVE = 0;

    private final MeterRegistry meterRegistry;

    public PriceFetchMetrics(MeterRegistry meterRegistry, BinanceRateLimiter binanceRateLimiter) {
        this.meterRegistry = meterRegistry;
        Gauge.builder(RATE_LIMIT_ACTIVE_METRIC, binanceRateLimiter, limiter -> limiter.isBlocked() ? ACTIVE : INACTIVE)
                .description(RATE_LIMIT_ACTIVE_DESCRIPTION)
                .register(meterRegistry);
    }

    public void recordFetchSuccess(String symbol, Duration duration) {
        recordFetch(symbol, SUCCESS_RESULT, duration);
    }

    public void recordFetchFallback(String symbol, Duration duration) {
        recordFetch(symbol, FALLBACK_RESULT, duration);
    }

    public void recordFetchRateLimited(String symbol, Duration duration) {
        recordFetch(symbol, RATE_LIMITED_RESULT, duration);
    }

    public void recordFetchError(String symbol, Duration duration) {
        recordFetch(symbol, ERROR_RESULT, duration);
    }

    public void recordFetchSkipped(String symbol) {
        incrementFetchCounter(symbol, SKIPPED_RESULT);
    }

    public void recordSaveSuccess(String symbol) {
        incrementSaveCounter(symbol, SUCCESS_RESULT);
    }

    public void recordSaveFailure(String symbol) {
        incrementSaveCounter(symbol, FAILURE_RESULT);
    }

    private void recordFetch(String symbol, String result, Duration duration) {
        incrementFetchCounter(symbol, result);
        Timer.builder(FETCH_DURATION_METRIC)
                .description(FETCH_DURATION_DESCRIPTION)
                .tag(SYMBOL_TAG, symbol)
                .tag(RESULT_TAG, result)
                .register(meterRegistry)
                .record(duration);
    }

    private void incrementFetchCounter(String symbol, String result) {
        Counter.builder(FETCH_METRIC)
                .description(FETCH_DESCRIPTION)
                .tag(SYMBOL_TAG, symbol)
                .tag(RESULT_TAG, result)
                .register(meterRegistry)
                .increment();
    }

    private void incrementSaveCounter(String symbol, String result) {
        Counter.builder(SAVE_METRIC)
                .description(SAVE_DESCRIPTION)
                .tag(SYMBOL_TAG, symbol)
                .tag(RESULT_TAG, result)
                .register(meterRegistry)
                .increment();
    }
}
