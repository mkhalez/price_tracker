package com.mkhalez.pricetracker.properties;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = BinanceProperties.BINANCE_PROPERTIES_PREFIX)
@Validated
@Getter
@Setter
@EqualsAndHashCode
@NoArgsConstructor
public class BinanceProperties {
    static final String BINANCE_PROPERTIES_PREFIX = "app.binance";

    @NotEmpty
    private String baseUrl;

    @Positive
    private int connectionTimeout;

    @Positive
    private int readTimeout;

    @NotEmpty
    private String symbol;

    @NotNull
    private Duration pollInterval;
}
