package com.mkhalez.pricetracker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(properties = "app.binance.poll-interval=PT1H")
@Import(TestcontainersConfiguration.class)
class PriceTrackerApplicationTests {
    private static final Instant FETCHED_AT = Instant.parse("2026-12-30T12:00:00Z");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanUp() {
        jdbcTemplate.execute("DELETE FROM prices");
    }

    @Test
    void contextLoads() {}

    @Test
    void liquibaseCreatesPricesTable() {
        jdbcTemplate.update(
                "INSERT INTO prices (symbol, price, fetched_at) VALUES (?, ?, ?)",
                "BNBUSDT",
                new BigDecimal("461.69671752"),
                OffsetDateTime.ofInstant(FETCHED_AT, ZoneOffset.UTC));

        List<PriceRow> rows = jdbcTemplate.query(
                "SELECT id, symbol, price, fetched_at FROM prices",
                (rs, rowNum) -> new PriceRow(
                        rs.getLong("id"),
                        rs.getString("symbol"),
                        rs.getBigDecimal("price"),
                        rs.getObject("fetched_at", OffsetDateTime.class).toInstant()));

        assertThat(rows).singleElement().satisfies(row -> {
            assertThat(row.id()).isPositive();
            assertThat(row.symbol()).isEqualTo("BNBUSDT");
            assertThat(row.price()).isEqualByComparingTo("461.69671752");
            assertThat(row.fetchedAt()).isEqualTo(FETCHED_AT);
        });
    }

    @Test
    void rejectsDuplicateSymbolAndFetchedAt() {
        savePrice("BNBUSDT", "461.69671752");

        assertThatThrownBy(() -> savePrice("BNBUSDT", "461.69677720"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsNonPositivePrice() {
        assertThatThrownBy(() -> savePrice("BNBUSDT", "0")).isInstanceOf(DataIntegrityViolationException.class);
    }

    private void savePrice(String symbol, String price) {
        jdbcTemplate.update(
                "INSERT INTO prices (symbol, price, fetched_at) VALUES (?, ?, ?)",
                symbol,
                new BigDecimal(price),
                OffsetDateTime.ofInstant(FETCHED_AT, ZoneOffset.UTC));
    }

    private record PriceRow(long id, String symbol, BigDecimal price, Instant fetchedAt) {}
}
