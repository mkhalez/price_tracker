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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/prices")
@AllArgsConstructor
public class PriceController {
    private final PriceQueryService priceQueryService;

    @GetMapping("/latest")
    public PriceResponse getLatestPrice() {
        return priceQueryService.getLatestPrice();
    }

    @GetMapping("/average")
    public AveragePriceResponse getAveragePrice(@Valid PriceRangeRequest request) {
        return priceQueryService.getAveragePrice(
                request.getFrom().toInstant(), request.getTo().toInstant());
    }

    @GetMapping
    public PricePageResponse getPrices(@Valid PricePageRequest request) {
        return priceQueryService.getPrices(
                request.getFrom().toInstant(), request.getTo().toInstant(), request.getPage(), request.getSize());
    }

    @GetMapping("/trend")
    public TrendResponse getTrend(@Valid PriceRangeRequest request) {
        return priceQueryService.getTrend(
                request.getFrom().toInstant(), request.getTo().toInstant());
    }
}
