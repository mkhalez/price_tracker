package com.mkhalez.pricetracker.controllers;

import com.mkhalez.pricetracker.infrastructure.dto.requests.PricePageRequest;
import com.mkhalez.pricetracker.infrastructure.dto.requests.PriceRangeRequest;
import com.mkhalez.pricetracker.infrastructure.dto.responses.AveragePriceResponse;
import com.mkhalez.pricetracker.infrastructure.dto.responses.PricePageResponse;
import com.mkhalez.pricetracker.infrastructure.dto.responses.PriceResponse;
import com.mkhalez.pricetracker.infrastructure.dto.responses.TrendResponse;
import com.mkhalez.pricetracker.services.PriceQueryService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@AllArgsConstructor
public class PriceController {
    private static final String API_PRICES_PATH = "/api/v1/prices";
    private static final String LATEST_PATH = API_PRICES_PATH + "/latest";
    private static final String AVERAGE_PATH = API_PRICES_PATH + "/average";
    private static final String TREND_PATH = API_PRICES_PATH + "/trend";

    private final PriceQueryService priceQueryService;

    @GetMapping(LATEST_PATH)
    public PriceResponse getLatestPrice() {
        return priceQueryService.getLatestPrice();
    }

    @GetMapping(AVERAGE_PATH)
    public AveragePriceResponse getAveragePrice(@Valid PriceRangeRequest request) {
        return priceQueryService.getAveragePrice(
                request.getFrom().toInstant(), request.getTo().toInstant());
    }

    @GetMapping(API_PRICES_PATH)
    public PricePageResponse getPrices(@Valid PricePageRequest request) {
        return priceQueryService.getPrices(
                request.getFrom().toInstant(), request.getTo().toInstant(), request.getPage(), request.getSize());
    }

    @GetMapping(TREND_PATH)
    public TrendResponse getTrend(@Valid PriceRangeRequest request) {
        return priceQueryService.getTrend(
                request.getFrom().toInstant(), request.getTo().toInstant());
    }
}
