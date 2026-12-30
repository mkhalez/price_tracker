package com.mkhalez.pricetracker;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import com.mkhalez.pricetracker.services.PriceService;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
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
import org.wiremock.spring.EnableWireMock;

@SpringBootTest(properties = "app.binance.poll-interval=PT1H")
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@EnableWireMock
class BinanceResilienceIntegrationTest {
    private static final String AVG_PRICE_PATH = "/api/v3/avgPrice";
    private static final String CIRCUIT_BREAKER_NAME = "binanceClient";
    private static final String RETRY_SCENARIO = "binance retry";
    private static final String FIRST_ATTEMPT_STATE = "first attempt";
    private static final String SECOND_ATTEMPT_STATE = "second attempt";
    private static final int OK_STATUS = 200;
    private static final int SERVER_ERROR_STATUS = 500;
    private static final int FAILURE_STUB_PRIORITY = 10;
    private static final int SUCCESS_STUB_PRIORITY = 1;
    private static final int RETRY_ATTEMPTS = 3;
    private static final int CALLS_TO_OPEN_CIRCUIT = 2;
    private static final long CIRCUIT_BREAKER_WAIT_MILLIS = 250;
    private static final String COUNT_PRICES_QUERY = "SELECT COUNT(*) FROM prices";

    @Autowired
    private PriceService priceService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM prices");
        WireMock.resetAllRequests();
        WireMock.resetAllScenarios();
        circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_NAME).reset();
    }

    @Test
    void retriesServerErrorsAndSavesPriceOnSuccess() {
        stubRetryScenario();

        Optional<PriceEntity> savedPrice = priceService.fetchAndSaveCurrentPrice();

        assertThat(savedPrice).isPresent();
        verify(RETRY_ATTEMPTS, getRequestedFor(urlPathEqualTo(AVG_PRICE_PATH)));
        assertThat(countPrices()).isEqualTo(1);
    }

    @Test
    void returnsEmptyAfterRetriesExhausted() {
        stubAlwaysFailingResponse();

        assertThat(priceService.fetchAndSaveCurrentPrice()).isEmpty();

        verify(RETRY_ATTEMPTS, getRequestedFor(urlPathEqualTo(AVG_PRICE_PATH)));
        assertThat(countPrices()).isZero();
    }

    @Test
    void opensCircuitBreakerAndRecoversAfterWaitDuration() throws InterruptedException {
        stubAlwaysFailingResponse();
        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_NAME);

        for (int i = 0; i < CALLS_TO_OPEN_CIRCUIT; i++) {
            assertThat(priceService.fetchAndSaveCurrentPrice()).isEmpty();
        }

        verify(CALLS_TO_OPEN_CIRCUIT * RETRY_ATTEMPTS, getRequestedFor(urlPathEqualTo(AVG_PRICE_PATH)));
        assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        assertThat(priceService.fetchAndSaveCurrentPrice()).isEmpty();

        verify(CALLS_TO_OPEN_CIRCUIT * RETRY_ATTEMPTS, getRequestedFor(urlPathEqualTo(AVG_PRICE_PATH)));
        assertThat(countPrices()).isZero();

        Thread.sleep(CIRCUIT_BREAKER_WAIT_MILLIS);
        stubSuccessfulResponse(SUCCESS_STUB_PRIORITY);

        assertThat(priceService.fetchAndSaveCurrentPrice()).isPresent();
        verify(CALLS_TO_OPEN_CIRCUIT * RETRY_ATTEMPTS + 1, getRequestedFor(urlPathEqualTo(AVG_PRICE_PATH)));
        assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        assertThat(countPrices()).isEqualTo(1);
    }

    private void stubRetryScenario() {
        WireMock.stubFor(get(urlPathEqualTo(AVG_PRICE_PATH))
                .inScenario(RETRY_SCENARIO)
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(SERVER_ERROR_STATUS))
                .willSetStateTo(FIRST_ATTEMPT_STATE));
        WireMock.stubFor(get(urlPathEqualTo(AVG_PRICE_PATH))
                .inScenario(RETRY_SCENARIO)
                .whenScenarioStateIs(FIRST_ATTEMPT_STATE)
                .willReturn(aResponse().withStatus(SERVER_ERROR_STATUS))
                .willSetStateTo(SECOND_ATTEMPT_STATE));
        WireMock.stubFor(get(urlPathEqualTo(AVG_PRICE_PATH))
                .inScenario(RETRY_SCENARIO)
                .whenScenarioStateIs(SECOND_ATTEMPT_STATE)
                .willReturn(successResponse()));
    }

    private void stubAlwaysFailingResponse() {
        WireMock.stubFor(get(urlPathEqualTo(AVG_PRICE_PATH))
                .atPriority(FAILURE_STUB_PRIORITY)
                .willReturn(aResponse().withStatus(SERVER_ERROR_STATUS)));
    }

    private void stubSuccessfulResponse(int priority) {
        WireMock.stubFor(
                get(urlPathEqualTo(AVG_PRICE_PATH)).atPriority(priority).willReturn(successResponse()));
    }

    private com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder successResponse() {
        return aResponse()
                .withStatus(OK_STATUS)
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .withBody("""
                        {
                          "mins": 5,
                          "price": "461.69671752",
                          "closeTime": 1798640310065
                        }
                        """);
    }

    private long countPrices() {
        Long count = jdbcTemplate.queryForObject(COUNT_PRICES_QUERY, Long.class);
        return count == null ? 0L : count;
    }
}
