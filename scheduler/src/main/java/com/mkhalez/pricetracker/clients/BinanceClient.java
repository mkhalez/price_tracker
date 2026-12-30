package com.mkhalez.pricetracker.clients;

import com.mkhalez.pricetracker.clients.dto.BinanceAvgPriceResponse;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;

public interface BinanceClient {
    @GetExchange("/api/v3/avgPrice")
    BinanceAvgPriceResponse getAvgPrice(@RequestParam("symbol") String symbol);
}
