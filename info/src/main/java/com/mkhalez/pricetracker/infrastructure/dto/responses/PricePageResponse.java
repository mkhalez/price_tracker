package com.mkhalez.pricetracker.infrastructure.dto.responses;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class PricePageResponse {
    private List<PriceResponse> items;
    private int page;
    private int size;
    private long totalElements;
    private boolean hasNext;
}
