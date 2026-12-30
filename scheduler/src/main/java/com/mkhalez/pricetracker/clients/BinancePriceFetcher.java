package com.mkhalez.pricetracker.clients;

import com.mkhalez.pricetracker.clients.dto.BinanceAvgPriceResponse;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
public class BinancePriceFetcher {
    private static final String BINANCE_CLIENT_INSTANCE = "binanceClient";

    private final BinanceClient binanceClient;

    @Retry(name = BINANCE_CLIENT_INSTANCE)
    public BinanceAvgPriceResponse fetchAvgPrice(String symbol) {
        return binanceClient.getAvgPrice(symbol);
    }
}
