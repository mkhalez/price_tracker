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
    private static final String PAGE_MIN_MESSAGE = "page must be greater than or equal to 0";
    private static final String SIZE_MIN_MESSAGE = "size must be greater than or equal to 1";

    @Min(value = MIN_PAGE, message = PAGE_MIN_MESSAGE)
    private int page = DEFAULT_PAGE;

    @Min(value = MIN_SIZE, message = SIZE_MIN_MESSAGE)
    private int size = DEFAULT_SIZE;
}
