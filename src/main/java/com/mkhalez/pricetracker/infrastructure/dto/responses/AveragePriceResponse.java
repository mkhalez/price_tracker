package com.mkhalez.pricetracker.infrastructure.dto.responses;

import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class AveragePriceResponse {
    private BigDecimal averagePrice;
}
