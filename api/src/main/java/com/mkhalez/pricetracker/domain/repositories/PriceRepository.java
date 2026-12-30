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
    Optional<PriceEntity> findTopBySymbolOrderByFetchedAtDesc(String symbol);

    @Query("""
            SELECT AVG(p.price)
            FROM PriceEntity p
            WHERE p.symbol = :symbol
              AND p.fetchedAt BETWEEN :from AND :to
            """)
    BigDecimal findAveragePrice(@Param("symbol") String symbol, @Param("from") Instant from, @Param("to") Instant to);

    Page<PriceEntity> findBySymbolAndFetchedAtBetween(String symbol, Instant from, Instant to, Pageable pageable);

    List<PriceEntity> findBySymbolAndFetchedAtBetweenOrderByFetchedAtAsc(String symbol, Instant from, Instant to);
}
