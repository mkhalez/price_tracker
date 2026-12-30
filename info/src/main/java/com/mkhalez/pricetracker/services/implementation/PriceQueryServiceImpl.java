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
import com.mkhalez.pricetracker.infrastructure.metrics.PriceQueryMetrics;
import com.mkhalez.pricetracker.mapper.PriceResponseMapper;
import com.mkhalez.pricetracker.properties.PriceProperties;
import com.mkhalez.pricetracker.services.PriceQueryService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@AllArgsConstructor
public class PriceQueryServiceImpl implements PriceQueryService {
    private static final String ACTION_KEY = "action";
    private static final String SYMBOL_KEY = "symbol";
    private static final String FROM_KEY = "from";
    private static final String TO_KEY = "to";
    private static final String PAGE_KEY = "page";
    private static final String SIZE_KEY = "size";
    private static final String TOTAL_ELEMENTS_KEY = "totalElements";
    private static final String FETCHED_AT_KEY = "fetchedAt";
    private static final String TREND_KEY = "trend";
    private static final String ENDPOINT_LATEST = "latest";
    private static final String ENDPOINT_AVERAGE = "average";
    private static final String ENDPOINT_PRICES = "prices";
    private static final String ENDPOINT_TREND = "trend";
    private static final String GET_LATEST_PRICE_ACTION = "get latest price";
    private static final String GET_AVERAGE_PRICE_ACTION = "get average price";
    private static final String GET_PRICES_ACTION = "get prices";
    private static final String GET_TREND_ACTION = "get trend";
    private static final String LATEST_PRICE_RETRIEVED_MESSAGE = "Latest price retrieved";
    private static final String AVERAGE_PRICE_RETRIEVED_MESSAGE = "Average price retrieved";
    private static final String PRICES_RETRIEVED_MESSAGE = "Prices retrieved";
    private static final String TREND_RETRIEVED_MESSAGE = "Trend retrieved";
    private static final String FETCHED_AT_SORT_PROPERTY = "fetchedAt";
    private static final String NO_PRICES_FOR_SYMBOL_MESSAGE = "No prices found for symbol ";
    private static final String IN_REQUESTED_RANGE_SUFFIX = " in the requested range";
    private static final String INVALID_PRICE_RANGE_MESSAGE = "Parameter 'from' must not be after 'to'";
    private static final int COMPARISON_ZERO = 0;

    private final PriceRepository priceRepository;
    private final PriceResponseMapper priceMapper;
    private final PriceProperties priceProperties;
    private final PriceQueryMetrics priceQueryMetrics;

    @Override
    public PriceResponse getLatestPrice() {
        String symbol = priceProperties.getSymbol();
        try {
            PriceEntity latestPrice = priceRepository
                    .findTopBySymbolOrderByFetchedAtDesc(symbol)
                    .orElseThrow(() -> new PriceNotFoundException(NO_PRICES_FOR_SYMBOL_MESSAGE + symbol));
            log.atInfo()
                    .addKeyValue(ACTION_KEY, GET_LATEST_PRICE_ACTION)
                    .addKeyValue(SYMBOL_KEY, latestPrice.getSymbol())
                    .addKeyValue(FETCHED_AT_KEY, latestPrice.getFetchedAt())
                    .log(LATEST_PRICE_RETRIEVED_MESSAGE);
            PriceResponse response = priceMapper.toResponse(latestPrice);
            priceQueryMetrics.recordSuccess(ENDPOINT_LATEST);
            return response;
        } catch (PriceNotFoundException exception) {
            priceQueryMetrics.recordNotFound(ENDPOINT_LATEST);
            throw exception;
        } catch (RuntimeException exception) {
            priceQueryMetrics.recordError(ENDPOINT_LATEST);
            throw exception;
        }
    }

    @Override
    public AveragePriceResponse getAveragePrice(Instant from, Instant to) {
        String symbol = priceProperties.getSymbol();
        try {
            validateRange(from, to);
            BigDecimal averagePrice = priceRepository.findAveragePrice(symbol, from, to);
            if (averagePrice == null) {
                throw new PriceNotFoundException(noPricesInRangeMessage(symbol));
            }
            log.atInfo()
                    .addKeyValue(ACTION_KEY, GET_AVERAGE_PRICE_ACTION)
                    .addKeyValue(SYMBOL_KEY, symbol)
                    .addKeyValue(FROM_KEY, from)
                    .addKeyValue(TO_KEY, to)
                    .log(AVERAGE_PRICE_RETRIEVED_MESSAGE);
            AveragePriceResponse response = new AveragePriceResponse(priceMapper.normalizeAmount(averagePrice));
            priceQueryMetrics.recordSuccess(ENDPOINT_AVERAGE);
            return response;
        } catch (InvalidPriceRangeException exception) {
            priceQueryMetrics.recordInvalidRange(ENDPOINT_AVERAGE);
            throw exception;
        } catch (PriceNotFoundException exception) {
            priceQueryMetrics.recordNotFound(ENDPOINT_AVERAGE);
            throw exception;
        } catch (RuntimeException exception) {
            priceQueryMetrics.recordError(ENDPOINT_AVERAGE);
            throw exception;
        }
    }

    @Override
    public PricePageResponse getPrices(Instant from, Instant to, int page, int size) {
        String symbol = priceProperties.getSymbol();
        try {
            validateRange(from, to);
            Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, FETCHED_AT_SORT_PROPERTY));
            Page<PriceEntity> prices = priceRepository.findBySymbolAndFetchedAtBetween(symbol, from, to, pageable);
            log.atInfo()
                    .addKeyValue(ACTION_KEY, GET_PRICES_ACTION)
                    .addKeyValue(SYMBOL_KEY, symbol)
                    .addKeyValue(FROM_KEY, from)
                    .addKeyValue(TO_KEY, to)
                    .addKeyValue(PAGE_KEY, prices.getNumber())
                    .addKeyValue(SIZE_KEY, prices.getSize())
                    .addKeyValue(TOTAL_ELEMENTS_KEY, prices.getTotalElements())
                    .log(PRICES_RETRIEVED_MESSAGE);
            PricePageResponse response = new PricePageResponse(
                    priceMapper.toResponses(prices.getContent()),
                    prices.getNumber(),
                    prices.getSize(),
                    prices.getTotalElements(),
                    prices.hasNext());
            priceQueryMetrics.recordSuccess(ENDPOINT_PRICES);
            return response;
        } catch (InvalidPriceRangeException exception) {
            priceQueryMetrics.recordInvalidRange(ENDPOINT_PRICES);
            throw exception;
        } catch (RuntimeException exception) {
            priceQueryMetrics.recordError(ENDPOINT_PRICES);
            throw exception;
        }
    }

    @Override
    public TrendResponse getTrend(Instant from, Instant to) {
        String symbol = priceProperties.getSymbol();
        try {
            validateRange(from, to);
            List<PriceEntity> prices =
                    priceRepository.findBySymbolAndFetchedAtBetweenOrderByFetchedAtAsc(symbol, from, to);
            if (prices.isEmpty()) {
                throw new PriceNotFoundException(noPricesInRangeMessage(symbol));
            }
            TrendResponse response =
                    new TrendResponse(symbol, formatDate(from), formatDate(to), calculateTrend(prices));
            log.atInfo()
                    .addKeyValue(ACTION_KEY, GET_TREND_ACTION)
                    .addKeyValue(SYMBOL_KEY, symbol)
                    .addKeyValue(FROM_KEY, from)
                    .addKeyValue(TO_KEY, to)
                    .addKeyValue(TREND_KEY, response.getTrend())
                    .log(TREND_RETRIEVED_MESSAGE);
            priceQueryMetrics.recordSuccess(ENDPOINT_TREND);
            return response;
        } catch (InvalidPriceRangeException exception) {
            priceQueryMetrics.recordInvalidRange(ENDPOINT_TREND);
            throw exception;
        } catch (PriceNotFoundException exception) {
            priceQueryMetrics.recordNotFound(ENDPOINT_TREND);
            throw exception;
        } catch (RuntimeException exception) {
            priceQueryMetrics.recordError(ENDPOINT_TREND);
            throw exception;
        }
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
