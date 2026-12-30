package com.mkhalez.pricetracker.infrastructure.dto.responses;

import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PriceResponse {
    private String symbol;
    private BigDecimal price;
    private String fetchedAt;
}
