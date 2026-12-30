package com.mkhalez.pricetracker.clients;

import com.mkhalez.pricetracker.clients.dto.BinanceAvgPriceResponse;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;

public interface BinanceClient {
    String AVG_PRICE_PATH = "/api/v3/avgPrice";
    String SYMBOL_PARAM = "symbol";

    @GetExchange(AVG_PRICE_PATH)
    BinanceAvgPriceResponse getAvgPrice(@RequestParam(SYMBOL_PARAM) String symbol);
}
