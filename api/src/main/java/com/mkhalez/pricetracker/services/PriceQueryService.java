package com.mkhalez.pricetracker.services;

import com.mkhalez.pricetracker.infrastructure.dto.responses.AveragePriceResponse;
import com.mkhalez.pricetracker.infrastructure.dto.responses.PricePageResponse;
import com.mkhalez.pricetracker.infrastructure.dto.responses.PriceResponse;
import com.mkhalez.pricetracker.infrastructure.dto.responses.TrendResponse;
import java.time.Instant;

public interface PriceQueryService {
    PriceResponse getLatestPrice();

    AveragePriceResponse getAveragePrice(Instant from, Instant to);

    PricePageResponse getPrices(Instant from, Instant to, int page, int size);

    TrendResponse getTrend(Instant from, Instant to);
}
