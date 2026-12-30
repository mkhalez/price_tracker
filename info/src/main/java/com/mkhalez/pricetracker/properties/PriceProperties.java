package com.mkhalez.pricetracker.properties;

import jakarta.validation.constraints.NotEmpty;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "app.price")
@Validated
@Getter
@Setter
@EqualsAndHashCode
@NoArgsConstructor
public class PriceProperties {
    @NotEmpty
    private String symbol;
}
