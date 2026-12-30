package com.mkhalez.pricetracker.infrastructure.dto.requests;

import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

@Getter
@Setter
public class PriceRangeRequest {
    private static final String FROM_REQUIRED_MESSAGE = "from is required";
    private static final String TO_REQUIRED_MESSAGE = "to is required";

    @NotNull(message = FROM_REQUIRED_MESSAGE)
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private OffsetDateTime from;

    @NotNull(message = TO_REQUIRED_MESSAGE)
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private OffsetDateTime to;
}
