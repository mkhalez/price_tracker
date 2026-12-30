package com.mkhalez.pricetracker.infrastructure.dto.responses;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.mkhalez.pricetracker.domain.models.PriceTrend;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class TrendResponse {
    private String symbol;

    @JsonProperty("start_date")
    private String startDate;

    @JsonProperty("end_date")
    private String endDate;

    private PriceTrend trend;
}
