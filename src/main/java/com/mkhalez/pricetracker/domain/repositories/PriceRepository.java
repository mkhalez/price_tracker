package com.mkhalez.pricetracker.domain.repositories;

import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PriceRepository extends JpaRepository<PriceEntity, Long> {
    String FIND_AVERAGE_PRICE_QUERY = """
            SELECT AVG(p.price)
            FROM PriceEntity p
            WHERE p.symbol = :symbol
              AND p.fetchedAt BETWEEN :from AND :to
            """;
    String SYMBOL_PARAM = "symbol";
    String FROM_PARAM = "from";
    String TO_PARAM = "to";

    Optional<PriceEntity> findTopBySymbolOrderByFetchedAtDesc(String symbol);

    @Query(FIND_AVERAGE_PRICE_QUERY)
    BigDecimal findAveragePrice(
            @Param(SYMBOL_PARAM) String symbol, @Param(FROM_PARAM) Instant from, @Param(TO_PARAM) Instant to);

    Page<PriceEntity> findBySymbolAndFetchedAtBetween(String symbol, Instant from, Instant to, Pageable pageable);

    List<PriceEntity> findBySymbolAndFetchedAtBetweenOrderByFetchedAtAsc(String symbol, Instant from, Instant to);
}
