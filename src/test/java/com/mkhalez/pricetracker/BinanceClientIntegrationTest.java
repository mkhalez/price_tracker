package com.mkhalez.pricetracker;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.client.WireMock;
import com.mkhalez.pricetracker.clients.BinanceClient;
import com.mkhalez.pricetracker.clients.dto.BinanceAvgPriceResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.HttpClientErrorException;
import org.wiremock.spring.EnableWireMock;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@EnableWireMock
class BinanceClientIntegrationTest {
    @Autowired
    private BinanceClient binanceClient;

    @BeforeEach
    void resetWireMock() {
        WireMock.resetAllRequests();
    }

    @Test
    void returnsAveragePriceFromBinance() {
        WireMock.stubFor(get(urlPathEqualTo("/api/v3/avgPrice"))
                .withQueryParam("symbol", equalTo("BNBUSDT"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withBody("""
                                {
                                  "mins": 5,
                                  "price": "461.69671752",
                                  "closeTime": 1798640310065,
                                  "ignoredField": "value"
                                }
                                """)));

        BinanceAvgPriceResponse response = binanceClient.getAvgPrice("BNBUSDT");

        assertThat(response.getMins()).isEqualTo(5);
        assertThat(response.getPrice()).isEqualByComparingTo("461.69671752");
        assertThat(response.getCloseTime()).isEqualTo(1798640310065L);
        verify(getRequestedFor(urlPathEqualTo("/api/v3/avgPrice")).withQueryParam("symbol", equalTo("BNBUSDT")));
    }

    @Test
    void propagatesBinanceErrorResponse() {
        WireMock.stubFor(get(urlPathEqualTo("/api/v3/avgPrice"))
                .willReturn(aResponse()
                        .withStatus(429)
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withHeader(HttpHeaders.RETRY_AFTER, "30")
                        .withBody("""
                                {"code": -1003, "msg": "Too many requests."}
                                """)));

        assertThatThrownBy(() -> binanceClient.getAvgPrice("BNBUSDT"))
                .isInstanceOf(HttpClientErrorException.TooManyRequests.class);
    }
}
