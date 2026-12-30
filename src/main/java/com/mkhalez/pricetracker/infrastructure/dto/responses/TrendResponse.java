package com.mkhalez.pricetracker.infrastructure.dto.responses;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.mkhalez.pricetracker.domain.models.PriceTrend;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class TrendResponse {
    private static final String START_DATE_PROPERTY = "start_date";
    private static final String END_DATE_PROPERTY = "end_date";

    private String symbol;

    @JsonProperty(START_DATE_PROPERTY)
    private String startDate;

    @JsonProperty(END_DATE_PROPERTY)
    private String endDate;

    private PriceTrend trend;
}
