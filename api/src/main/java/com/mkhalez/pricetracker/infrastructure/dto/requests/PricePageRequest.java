package com.mkhalez.pricetracker.infrastructure.dto.requests;

import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PricePageRequest extends PriceRangeRequest {
    private static final int MIN_PAGE = 0;
    private static final int MIN_SIZE = 1;
    private static final int DEFAULT_PAGE = MIN_PAGE;
    private static final int DEFAULT_SIZE = 20;

    @Min(value = MIN_PAGE, message = "page must be greater than or equal to 0")
    private int page = DEFAULT_PAGE;

    @Min(value = MIN_SIZE, message = "size must be greater than or equal to 1")
    private int size = DEFAULT_SIZE;
}
