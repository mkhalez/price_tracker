package com.mkhalez.pricetracker;

import static org.assertj.core.api.Assertions.assertThat;

import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import com.mkhalez.pricetracker.domain.repositories.PriceRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(properties = "app.binance.poll-interval=PT1H")
@Import(TestcontainersConfiguration.class)
class PriceRepositoryIntegrationTest {
    private static final String SYMBOL = "BNBUSDT";
    private static final Instant BASE_TIME = Instant.parse("2026-12-30T12:00:00Z");

    @Autowired
    private PriceRepository priceRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanUp() {
        jdbcTemplate.execute("DELETE FROM prices");
    }

    @Test
    void findsLatestPriceForSymbol() {
        save(SYMBOL, "100", BASE_TIME);
        save(SYMBOL, "101", BASE_TIME.plusSeconds(30));
        save("ETHUSDT", "2000", BASE_TIME.plusSeconds(60));

        PriceEntity latest =
                priceRepository.findTopBySymbolOrderByFetchedAtDesc(SYMBOL).orElseThrow();

        assertThat(latest.getPrice()).isEqualByComparingTo("101");
        assertThat(latest.getFetchedAt()).isEqualTo(BASE_TIME.plusSeconds(30));
    }

    @Test
    void returnsEmptyLatestPriceWhenSymbolHasNoRecords() {
        save("ETHUSDT", "2000", BASE_TIME);

        assertThat(priceRepository.findTopBySymbolOrderByFetchedAtDesc(SYMBOL)).isEmpty();
    }

    @Test
    void calculatesAveragePriceInInclusiveRange() {
        save(SYMBOL, "100", BASE_TIME.minusSeconds(1));
        save(SYMBOL, "100", BASE_TIME);
        save(SYMBOL, "200", BASE_TIME.plusSeconds(30));
        save(SYMBOL, "300", BASE_TIME.plusSeconds(60));
        save(SYMBOL, "500", BASE_TIME.plusSeconds(61));
        save("ETHUSDT", "1000", BASE_TIME.plusSeconds(30));

        BigDecimal average = priceRepository.findAveragePrice(SYMBOL, BASE_TIME, BASE_TIME.plusSeconds(60));

        assertThat(average).isEqualByComparingTo("200");
    }

    @Test
    void returnsNullAverageWhenNoPricesInRange() {
        save("ETHUSDT", "1000", BASE_TIME);

        assertThat(priceRepository.findAveragePrice(SYMBOL, BASE_TIME, BASE_TIME.plusSeconds(60)))
                .isNull();
    }

    @Test
    void findsPricesPageInRangeOrderedByFetchedAtDesc() {
        save(SYMBOL, "100", BASE_TIME);
        save(SYMBOL, "200", BASE_TIME.plusSeconds(30));
        save(SYMBOL, "300", BASE_TIME.plusSeconds(60));
        save(SYMBOL, "400", BASE_TIME.plusSeconds(90));
        save("ETHUSDT", "1000", BASE_TIME.plusSeconds(30));
        Pageable firstPageable = PageRequest.of(0, 2, Sort.by(Sort.Direction.DESC, "fetchedAt"));

        Page<PriceEntity> firstPage = priceRepository.findBySymbolAndFetchedAtBetween(
                SYMBOL, BASE_TIME, BASE_TIME.plusSeconds(60), firstPageable);

        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(firstPage.hasNext()).isTrue();
        assertThat(firstPage.getContent())
                .extracting(PriceEntity::getFetchedAt)
                .containsExactly(BASE_TIME.plusSeconds(60), BASE_TIME.plusSeconds(30));

        Pageable secondPageable = PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "fetchedAt"));
        Page<PriceEntity> secondPage = priceRepository.findBySymbolAndFetchedAtBetween(
                SYMBOL, BASE_TIME, BASE_TIME.plusSeconds(60), secondPageable);

        assertThat(secondPage.getTotalElements()).isEqualTo(3);
        assertThat(secondPage.hasNext()).isFalse();
        assertThat(secondPage.getContent())
                .extracting(PriceEntity::getFetchedAt)
                .containsExactly(BASE_TIME);
    }

    @Test
    void findsPricesInRangeOrderedByFetchedAtAsc() {
        save(SYMBOL, "300", BASE_TIME.plusSeconds(60));
        save(SYMBOL, "100", BASE_TIME);
        save(SYMBOL, "200", BASE_TIME.plusSeconds(30));
        save(SYMBOL, "400", BASE_TIME.plusSeconds(61));

        List<PriceEntity> prices = priceRepository.findBySymbolAndFetchedAtBetweenOrderByFetchedAtAsc(
                SYMBOL, BASE_TIME, BASE_TIME.plusSeconds(60));

        assertThat(prices)
                .extracting(PriceEntity::getFetchedAt)
                .containsExactly(BASE_TIME, BASE_TIME.plusSeconds(30), BASE_TIME.plusSeconds(60));
    }

    private void save(String symbol, String price, Instant fetchedAt) {
        priceRepository.saveAndFlush(new PriceEntity(null, symbol, new BigDecimal(price), fetchedAt));
    }
}
