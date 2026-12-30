package com.mkhalez.pricetracker;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import com.mkhalez.pricetracker.services.PriceService;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.wiremock.spring.EnableWireMock;

@SpringBootTest(properties = "app.binance.poll-interval=PT1H")
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@EnableWireMock
class BinanceRateLimitIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");
    private static final String AVG_PRICE_PATH = "/api/v3/avgPrice";
    private static final String RATE_LIMIT_SCENARIO = "binance rate limit";
    private static final String SUCCESS_STATE = "success";
    private static final int TOO_MANY_REQUESTS_STATUS = 429;
    private static final int OK_STATUS = 200;
    private static final String RETRY_AFTER_SECONDS = "30";
    private static final String COUNT_PRICES_QUERY = "SELECT COUNT(*) FROM prices";

    @Autowired
    private PriceService priceService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM prices");
        WireMock.resetAllRequests();
        WireMock.resetAllScenarios();
    }

    @Test
    void skipsCallsUntilRetryAfterExpiresAndThenSavesPrice() {
        when(clock.instant()).thenReturn(NOW);
        stubRateLimitedResponse();
        stubSuccessfulResponse();

        assertThat(priceService.fetchAndSaveCurrentPrice()).isEmpty();
        verify(1, getRequestedFor(urlPathEqualTo(AVG_PRICE_PATH)));
        assertThat(countPrices()).isZero();

        assertThat(priceService.fetchAndSaveCurrentPrice()).isEmpty();
        verify(1, getRequestedFor(urlPathEqualTo(AVG_PRICE_PATH)));
        assertThat(countPrices()).isZero();

        when(clock.instant()).thenReturn(NOW.plusSeconds(31));

        Optional<PriceEntity> savedPrice = priceService.fetchAndSaveCurrentPrice();

        assertThat(savedPrice).isPresent();
        assertThat(savedPrice.get().getSymbol()).isEqualTo("BNBUSDT");
        assertThat(savedPrice.get().getPrice()).isEqualByComparingTo("461.69671752");
        verify(2, getRequestedFor(urlPathEqualTo(AVG_PRICE_PATH)));
        assertThat(countPrices()).isEqualTo(1);
    }

    private long countPrices() {
        Long count = jdbcTemplate.queryForObject(COUNT_PRICES_QUERY, Long.class);
        return count == null ? 0L : count;
    }

    private void stubRateLimitedResponse() {
        WireMock.stubFor(get(urlPathEqualTo(AVG_PRICE_PATH))
                .inScenario(RATE_LIMIT_SCENARIO)
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse()
                        .withStatus(TOO_MANY_REQUESTS_STATUS)
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withHeader(HttpHeaders.RETRY_AFTER, RETRY_AFTER_SECONDS)
                        .withBody("""
                                {"code": -1003, "msg": "Too many requests."}
                                """))
                .willSetStateTo(SUCCESS_STATE));
    }

    private void stubSuccessfulResponse() {
        WireMock.stubFor(get(urlPathEqualTo(AVG_PRICE_PATH))
                .inScenario(RATE_LIMIT_SCENARIO)
                .whenScenarioStateIs(SUCCESS_STATE)
                .willReturn(aResponse()
                        .withStatus(OK_STATUS)
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withBody("""
                                {
                                  "mins": 5,
                                  "price": "461.69671752",
                                  "closeTime": 1798640310065
                                }
                                """)));
    }
}
