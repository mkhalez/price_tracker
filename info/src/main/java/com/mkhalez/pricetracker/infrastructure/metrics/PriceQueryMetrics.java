package com.mkhalez.pricetracker.infrastructure.metrics;

import com.mkhalez.pricetracker.domain.repositories.PriceRepository;
import com.mkhalez.pricetracker.properties.PriceProperties;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class PriceQueryMetrics {
    private static final String QUERY_METRIC = "price.query";
    private static final String LATEST_TIMESTAMP_METRIC = "price.latest.timestamp.seconds";
    private static final String ENDPOINT_TAG = "endpoint";
    private static final String RESULT_TAG = "result";
    private static final String SYMBOL_TAG = "symbol";
    private static final String SUCCESS_RESULT = "success";
    private static final String NOT_FOUND_RESULT = "not_found";
    private static final String INVALID_RANGE_RESULT = "invalid_range";
    private static final String ERROR_RESULT = "error";
    private static final String QUERY_DESCRIPTION = "Price API query results";
    private static final String LATEST_TIMESTAMP_DESCRIPTION = "Unix timestamp in seconds of the latest saved price";
    private static final double NO_PRICE_TIMESTAMP = 0.0;

    private final MeterRegistry meterRegistry;

    public PriceQueryMetrics(
            MeterRegistry meterRegistry, PriceRepository priceRepository, PriceProperties priceProperties) {
        this.meterRegistry = meterRegistry;
        String symbol = priceProperties.getSymbol();
        Gauge.builder(LATEST_TIMESTAMP_METRIC, priceRepository, repository -> latestTimestamp(repository, symbol))
                .description(LATEST_TIMESTAMP_DESCRIPTION)
                .tag(SYMBOL_TAG, symbol)
                .register(meterRegistry);
    }

    public void recordSuccess(String endpoint) {
        record(endpoint, SUCCESS_RESULT);
    }

    public void recordNotFound(String endpoint) {
        record(endpoint, NOT_FOUND_RESULT);
    }

    public void recordInvalidRange(String endpoint) {
        record(endpoint, INVALID_RANGE_RESULT);
    }

    public void recordError(String endpoint) {
        record(endpoint, ERROR_RESULT);
    }

    private double latestTimestamp(PriceRepository priceRepository, String symbol) {
        try {
            return priceRepository
                    .findTopBySymbolOrderByFetchedAtDesc(symbol)
                    .map(price -> (double) price.getFetchedAt().getEpochSecond())
                    .orElse(NO_PRICE_TIMESTAMP);
        } catch (RuntimeException exception) {
            return NO_PRICE_TIMESTAMP;
        }
    }

    private void record(String endpoint, String result) {
        Counter.builder(QUERY_METRIC)
                .description(QUERY_DESCRIPTION)
                .tag(ENDPOINT_TAG, endpoint)
                .tag(RESULT_TAG, result)
                .register(meterRegistry)
                .increment();
    }
}
