package com.mkhalez.pricetracker.clients.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BinanceAvgPriceResponse {
    private int mins;
    private BigDecimal price;
    private long closeTime;
}
