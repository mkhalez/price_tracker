package com.mkhalez.pricetracker.scheduler;

import com.mkhalez.pricetracker.services.PriceService;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@AllArgsConstructor
public class PriceScheduler {
    private static final String POLL_INTERVAL_PROPERTY = "${app.binance.poll-interval}";

    private final PriceService priceService;

    @Scheduled(fixedDelayString = POLL_INTERVAL_PROPERTY, initialDelayString = POLL_INTERVAL_PROPERTY)
    public void update() {
        priceService.fetchAndSaveCurrentPrice();
    }
}
