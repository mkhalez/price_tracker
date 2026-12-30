package com.mkhalez.pricetracker.clients;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.mkhalez.pricetracker.clients.dto.BinanceAvgPriceResponse;
import java.math.BigDecimal;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;

class BinancePriceGatewayTest {
    private static final String SYMBOL = "BNBUSDT";

    private final BinancePriceFetcher binancePriceFetcher = mock(BinancePriceFetcher.class);
    private final BinancePriceGateway binancePriceGateway = new BinancePriceGateway(binancePriceFetcher);
    private final Logger logger = (Logger) LoggerFactory.getLogger(BinancePriceGateway.class);
    private final ListAppender<ILoggingEvent> logAppender = new ListAppender<>();

    @BeforeEach
    void attachLogAppender() {
        logAppender.start();
        logger.addAppender(logAppender);
    }

    @AfterEach
    void detachLogAppender() {
        logger.detachAppender(logAppender);
    }

    @Test
    void returnsPriceFromFetcher() {
        BinanceAvgPriceResponse response = response();
        when(binancePriceFetcher.fetchAvgPrice(SYMBOL)).thenReturn(response);

        assertThat(binancePriceGateway.fetchAvgPrice(SYMBOL)).contains(response);
        assertThat(logAppender.list).isEmpty();
    }

    @Test
    void fallbackReturnsEmptyAndLogsForGenericFailure() {
        ResourceAccessException exception = new ResourceAccessException("Binance timeout");

        assertThat(binancePriceGateway.fetchFallback(SYMBOL, exception)).isEmpty();

        assertThat(logAppender.list).hasSize(1);
        ILoggingEvent event = logAppender.list.getFirst();
        assertThat(event.getFormattedMessage()).isEqualTo("Binance request failed, skipping price fetch");
        assertThat(keyValues(event)).containsEntry("action", "binance fallback").containsEntry("symbol", SYMBOL);
        assertThat(event.getThrowableProxy()).isNotNull();
        assertThat(event.getThrowableProxy().getClassName()).isEqualTo(ResourceAccessException.class.getName());
    }

    @Test
    void fallbackRethrowsHttpClientErrorException() {
        HttpClientErrorException exception = HttpClientErrorException.create(
                HttpStatusCode.valueOf(429), "Too Many Requests", new HttpHeaders(), new byte[0], null);

        assertThatThrownBy(() -> binancePriceGateway.fetchFallback(SYMBOL, exception))
                .isSameAs(exception);
        assertThat(logAppender.list).isEmpty();
    }

    private Map<String, String> keyValues(ILoggingEvent event) {
        return event.getKeyValuePairs().stream()
                .collect(Collectors.toMap(keyValue -> keyValue.key, keyValue -> String.valueOf(keyValue.value)));
    }

    private BinanceAvgPriceResponse response() {
        BinanceAvgPriceResponse response = new BinanceAvgPriceResponse();
        response.setMins(5);
        response.setPrice(new BigDecimal("461.69671752"));
        response.setCloseTime(1798640310065L);
        return response;
    }
}
