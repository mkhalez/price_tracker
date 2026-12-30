package com.mkhalez.pricetracker.services.implementation;

import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import com.mkhalez.pricetracker.domain.models.PriceTrend;
import com.mkhalez.pricetracker.domain.repositories.PriceRepository;
import com.mkhalez.pricetracker.infrastructure.dto.responses.AveragePriceResponse;
import com.mkhalez.pricetracker.infrastructure.dto.responses.PricePageResponse;
import com.mkhalez.pricetracker.infrastructure.dto.responses.PriceResponse;
import com.mkhalez.pricetracker.infrastructure.dto.responses.TrendResponse;
import com.mkhalez.pricetracker.infrastructure.exceptions.InvalidPriceRangeException;
import com.mkhalez.pricetracker.infrastructure.exceptions.PriceNotFoundException;
import com.mkhalez.pricetracker.mapper.PriceResponseMapper;
import com.mkhalez.pricetracker.properties.PriceProperties;
import com.mkhalez.pricetracker.services.PriceQueryService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
public class PriceQueryServiceImpl implements PriceQueryService {
    private static final String FETCHED_AT_SORT_PROPERTY = "fetchedAt";
    private static final String NO_PRICES_FOR_SYMBOL_MESSAGE = "No prices found for symbol ";
    private static final String IN_REQUESTED_RANGE_SUFFIX = " in the requested range";
    private static final String INVALID_PRICE_RANGE_MESSAGE = "Parameter 'from' must not be after 'to'";
    private static final int COMPARISON_ZERO = 0;

    private final PriceRepository priceRepository;
    private final PriceResponseMapper priceMapper;
    private final PriceProperties priceProperties;

    @Override
    public PriceResponse getLatestPrice() {
        String symbol = priceProperties.getSymbol();
        PriceEntity latestPrice = priceRepository
                .findTopBySymbolOrderByFetchedAtDesc(symbol)
                .orElseThrow(() -> new PriceNotFoundException(NO_PRICES_FOR_SYMBOL_MESSAGE + symbol));
        return priceMapper.toResponse(latestPrice);
    }

    @Override
    public AveragePriceResponse getAveragePrice(Instant from, Instant to) {
        validateRange(from, to);
        String symbol = priceProperties.getSymbol();
        BigDecimal averagePrice = priceRepository.findAveragePrice(symbol, from, to);
        if (averagePrice == null) {
            throw new PriceNotFoundException(noPricesInRangeMessage(symbol));
        }
        return new AveragePriceResponse(priceMapper.normalizeAmount(averagePrice));
    }

    @Override
    public PricePageResponse getPrices(Instant from, Instant to, int page, int size) {
        validateRange(from, to);
        String symbol = priceProperties.getSymbol();
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, FETCHED_AT_SORT_PROPERTY));
        Page<PriceEntity> prices = priceRepository.findBySymbolAndFetchedAtBetween(symbol, from, to, pageable);
        return new PricePageResponse(
                priceMapper.toResponses(prices.getContent()),
                prices.getNumber(),
                prices.getSize(),
                prices.getTotalElements(),
                prices.hasNext());
    }

    @Override
    public TrendResponse getTrend(Instant from, Instant to) {
        validateRange(from, to);
        String symbol = priceProperties.getSymbol();
        List<PriceEntity> prices = priceRepository.findBySymbolAndFetchedAtBetweenOrderByFetchedAtAsc(symbol, from, to);
        if (prices.isEmpty()) {
            throw new PriceNotFoundException(noPricesInRangeMessage(symbol));
        }
        return new TrendResponse(symbol, formatDate(from), formatDate(to), calculateTrend(prices));
    }

    private void validateRange(Instant from, Instant to) {
        if (from.isAfter(to)) {
            throw new InvalidPriceRangeException(INVALID_PRICE_RANGE_MESSAGE);
        }
    }

    private PriceTrend calculateTrend(List<PriceEntity> prices) {
        BigDecimal firstPrice = prices.getFirst().getPrice();
        BigDecimal lastPrice = prices.getLast().getPrice();
        int comparison = lastPrice.compareTo(firstPrice);
        if (comparison > COMPARISON_ZERO) {
            return PriceTrend.UPWARD;
        }
        if (comparison < COMPARISON_ZERO) {
            return PriceTrend.DOWNWARD;
        }
        return PriceTrend.FLAT;
    }

    private String noPricesInRangeMessage(String symbol) {
        return NO_PRICES_FOR_SYMBOL_MESSAGE + symbol + IN_REQUESTED_RANGE_SUFFIX;
    }

    private String formatDate(Instant instant) {
        return LocalDate.ofInstant(instant, ZoneOffset.UTC).toString();
    }
}
