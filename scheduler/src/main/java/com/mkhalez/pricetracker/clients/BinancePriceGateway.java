package com.mkhalez.pricetracker.clients;

import com.mkhalez.pricetracker.clients.dto.BinanceAvgPriceResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;

@Slf4j
@Component
@AllArgsConstructor
public class BinancePriceGateway {
    private static final String BINANCE_CLIENT_INSTANCE = "binanceClient";
    private static final String FALLBACK_METHOD = "fetchFallback";
    private static final String ACTION_KEY = "action";
    private static final String SYMBOL_KEY = "symbol";
    private static final String BINANCE_FALLBACK_ACTION = "binance fallback";
    private static final String BINANCE_FALLBACK_MESSAGE = "Binance request failed, skipping price fetch";

    private final BinancePriceFetcher binancePriceFetcher;

    @CircuitBreaker(name = BINANCE_CLIENT_INSTANCE, fallbackMethod = FALLBACK_METHOD)
    public Optional<BinanceAvgPriceResponse> fetchAvgPrice(String symbol) {
        return Optional.of(binancePriceFetcher.fetchAvgPrice(symbol));
    }

    public Optional<BinanceAvgPriceResponse> fetchFallback(String symbol, Exception exception) {
        if (exception instanceof HttpClientErrorException httpClientErrorException) {
            throw httpClientErrorException;
        }

        log.atWarn()
                .addKeyValue(ACTION_KEY, BINANCE_FALLBACK_ACTION)
                .addKeyValue(SYMBOL_KEY, symbol)
                .setCause(exception)
                .log(BINANCE_FALLBACK_MESSAGE);
        return Optional.empty();
    }
}
