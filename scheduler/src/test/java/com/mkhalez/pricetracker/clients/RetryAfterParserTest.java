package com.mkhalez.pricetracker.clients;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RetryAfterParserTest {
    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");

    @Test
    void parsesSeconds() {
        assertThat(RetryAfterParser.parse("30", NOW)).contains(Duration.ofSeconds(30));
    }

    @Test
    void parsesHttpDate() {
        assertThat(RetryAfterParser.parse("Wed, 30 Dec 2026 12:01:30 GMT", NOW)).contains(Duration.ofSeconds(90));
    }

    @Test
    void returnsZeroForHttpDateInPast() {
        assertThat(RetryAfterParser.parse("Wed, 30 Dec 2026 11:59:00 GMT", NOW)).contains(Duration.ZERO);
    }

    @Test
    void returnsEmptyForBlankNullNegativeAndInvalidValues() {
        assertThat(RetryAfterParser.parse(null, NOW)).isEmpty();
        assertThat(RetryAfterParser.parse("  ", NOW)).isEmpty();
        assertThat(RetryAfterParser.parse("-5", NOW)).isEmpty();
        assertThat(RetryAfterParser.parse("not-a-value", NOW)).isEmpty();
    }
}
