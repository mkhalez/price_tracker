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
    private final PriceService priceService;

    @Scheduled(fixedDelayString = "${app.binance.poll-interval}", initialDelayString = "${app.binance.poll-interval}")
    public void update() {
        priceService.fetchAndSaveCurrentPrice();
    }
}
