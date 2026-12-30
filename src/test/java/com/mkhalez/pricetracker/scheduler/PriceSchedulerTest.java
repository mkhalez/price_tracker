package com.mkhalez.pricetracker.scheduler;

import static org.mockito.Mockito.verify;

import com.mkhalez.pricetracker.services.PriceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PriceSchedulerTest {
    @Mock
    private PriceService priceService;

    @InjectMocks
    private PriceScheduler priceScheduler;

    @Test
    void delegatesPriceCollectionToService() {
        priceScheduler.update();

        verify(priceService).fetchAndSaveCurrentPrice();
    }
}
