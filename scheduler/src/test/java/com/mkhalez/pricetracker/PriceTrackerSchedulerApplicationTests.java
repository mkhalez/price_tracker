package com.mkhalez.pricetracker;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest(properties = "app.binance.poll-interval=PT1H")
@Import(TestcontainersConfiguration.class)
class PriceTrackerSchedulerApplicationTests {
    @Test
    void contextLoads() {}
}
