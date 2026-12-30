package com.mkhalez.pricetracker.infrastructure.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import com.mkhalez.pricetracker.domain.repositories.PriceRepository;
import com.mkhalez.pricetracker.properties.PriceProperties;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PriceQueryMetricsTest {
    private static final String SYMBOL = "BNBUSDT";
    private static final Instant FETCHED_AT = Instant.parse("2026-12-30T12:00:00Z");

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
    private final PriceRepository priceRepository = mock(PriceRepository.class);
    private PriceQueryMetrics metrics;

    @BeforeEach
    void setUp() {
        PriceProperties properties = new PriceProperties();
        properties.setSymbol(SYMBOL);
        metrics = new PriceQueryMetrics(meterRegistry, priceRepository, properties);
    }

    @Test
    void recordsQueryResults() {
        metrics.recordSuccess("latest");
        metrics.recordNotFound("average");
        metrics.recordInvalidRange("prices");
        metrics.recordError("trend");

        assertThat(counter("latest", "success")).isEqualTo(1.0);
        assertThat(counter("average", "not_found")).isEqualTo(1.0);
        assertThat(counter("prices", "invalid_range")).isEqualTo(1.0);
        assertThat(counter("trend", "error")).isEqualTo(1.0);
    }

    @Test
    void exposesLatestPriceTimestampGauge() {
        when(priceRepository.findTopBySymbolOrderByFetchedAtDesc(SYMBOL))
                .thenReturn(Optional.of(new PriceEntity(1L, SYMBOL, new BigDecimal("100"), FETCHED_AT)));

        assertThat(meterRegistry
                        .get("price.latest.timestamp.seconds")
                        .tags("symbol", SYMBOL)
                        .gauge()
                        .value())
                .isEqualTo((double) FETCHED_AT.getEpochSecond());
    }

    @Test
    void exposesZeroTimestampWhenNoPricesExist() {
        when(priceRepository.findTopBySymbolOrderByFetchedAtDesc(SYMBOL)).thenReturn(Optional.empty());

        assertThat(meterRegistry
                        .get("price.latest.timestamp.seconds")
                        .tags("symbol", SYMBOL)
                        .gauge()
                        .value())
                .isZero();
    }

    private double counter(String endpoint, String result) {
        return meterRegistry
                .get("price.query")
                .tags("endpoint", endpoint, "result", result)
                .counter()
                .count();
    }
}
