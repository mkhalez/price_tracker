package com.mkhalez.pricetracker.dto.requests;

import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PricePageRequest extends PriceRangeRequest {
    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_SIZE = 20;

    @Min(value = 0, message = "page must be greater than or equal to 0")
    private int page = DEFAULT_PAGE;

    @Min(value = 1, message = "size must be greater than or equal to 1")
    private int size = DEFAULT_SIZE;
}
