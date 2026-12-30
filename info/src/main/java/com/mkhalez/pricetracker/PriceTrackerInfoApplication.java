package com.mkhalez.pricetracker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class PriceTrackerInfoApplication {
    public static void main(String[] args) {
        SpringApplication.run(PriceTrackerInfoApplication.class, args);
    }
}
