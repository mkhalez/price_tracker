package com.mkhalez.pricetracker.domain.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = PriceEntity.TABLE_NAME)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PriceEntity {
    static final String TABLE_NAME = "prices";
    private static final String SYMBOL_COLUMN = "symbol";
    private static final String PRICE_COLUMN = "price";
    private static final String FETCHED_AT_COLUMN = "fetched_at";
    private static final int SYMBOL_MAX_LENGTH = 32;
    private static final int PRICE_PRECISION = 38;
    private static final int PRICE_SCALE = 18;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = SYMBOL_COLUMN, nullable = false, length = SYMBOL_MAX_LENGTH)
    private String symbol;

    @Column(name = PRICE_COLUMN, nullable = false, precision = PRICE_PRECISION, scale = PRICE_SCALE)
    private BigDecimal price;

    @Column(name = FETCHED_AT_COLUMN, nullable = false)
    private Instant fetchedAt;
}
