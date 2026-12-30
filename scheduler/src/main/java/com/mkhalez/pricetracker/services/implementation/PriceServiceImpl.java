package com.mkhalez.pricetracker.services.implementation;

import com.mkhalez.pricetracker.clients.BinancePriceGateway;
import com.mkhalez.pricetracker.clients.BinanceRateLimiter;
import com.mkhalez.pricetracker.clients.dto.BinanceAvgPriceResponse;
import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import com.mkhalez.pricetracker.domain.repositories.PriceRepository;
import com.mkhalez.pricetracker.infrastructure.metrics.PriceFetchMetrics;
import com.mkhalez.pricetracker.mapper.PriceMapper;
import com.mkhalez.pricetracker.properties.BinanceProperties;
import com.mkhalez.pricetracker.services.PriceService;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;

@Slf4j
@Service
@AllArgsConstructor
public class PriceServiceImpl implements PriceService {
    private static final String ACTION_KEY = "action";
    private static final String SYMBOL_KEY = "symbol";
    private static final String PRICE_KEY = "price";
    private static final String FETCHED_AT_KEY = "fetchedAt";
    private static final String STATUS_KEY = "status";
    private static final String BLOCKED_UNTIL_KEY = "blockedUntil";
    private static final String FETCH_PRICE_ACTION = "fetch price from Binance";
    private static final String SAVE_PRICE_ACTION = "save price";
    private static final String SKIP_FETCH_ACTION = "skip price fetch";
    private static final String RATE_LIMIT_ACTION = "binance rate limit";
    private static final String FAILED_FETCH_PRICE_MESSAGE = "Failed to fetch price from Binance";
    private static final String SAVED_PRICE_MESSAGE = "Saved price";
    private static final String FAILED_SAVE_PRICE_MESSAGE = "Failed to save price";
    private static final String SKIPPED_FETCH_MESSAGE = "Skipped price fetch due to Binance rate limit";
    private static final String RATE_LIMIT_MESSAGE = "Binance rate limit reached";
    private static final Duration DEFAULT_RATE_LIMIT_WAIT = Duration.ofSeconds(60);
    private static final Set<Integer> RATE_LIMIT_STATUSES = Set.of(429, 418);

    private final BinancePriceGateway binancePriceGateway;
    private final PriceRepository priceRepository;
    private final PriceMapper priceMapper;
    private final BinanceProperties binanceProperties;
    private final BinanceRateLimiter binanceRateLimiter;
    private final PriceFetchMetrics priceFetchMetrics;

    @Override
    public Optional<PriceEntity> fetchAndSaveCurrentPrice() {
        String symbol = binanceProperties.getSymbol();

        if (binanceRateLimiter.isBlocked()) {
            log.atWarn()
                    .addKeyValue(ACTION_KEY, SKIP_FETCH_ACTION)
                    .addKeyValue(SYMBOL_KEY, symbol)
                    .addKeyValue(BLOCKED_UNTIL_KEY, binanceRateLimiter.getBlockedUntil())
                    .log(SKIPPED_FETCH_MESSAGE);
            priceFetchMetrics.recordFetchSkipped(symbol);
            return Optional.empty();
        }

        long fetchStartNanos = System.nanoTime();
        Optional<BinanceAvgPriceResponse> response;
        try {
            response = binancePriceGateway.fetchAvgPrice(symbol);
        } catch (RuntimeException exception) {
            Duration fetchDuration = elapsedSince(fetchStartNanos);
            if (exception instanceof RestClientResponseException responseException
                    && RATE_LIMIT_STATUSES.contains(
                            responseException.getStatusCode().value())) {
                String retryAfter = responseException.getResponseHeaders() != null
                        ? responseException.getResponseHeaders().getFirst(HttpHeaders.RETRY_AFTER)
                        : null;
                binanceRateLimiter.blockForRetryAfter(retryAfter, DEFAULT_RATE_LIMIT_WAIT);
                log.atWarn()
                        .addKeyValue(ACTION_KEY, RATE_LIMIT_ACTION)
                        .addKeyValue(SYMBOL_KEY, symbol)
                        .addKeyValue(
                                STATUS_KEY, responseException.getStatusCode().value())
                        .addKeyValue(BLOCKED_UNTIL_KEY, binanceRateLimiter.getBlockedUntil())
                        .setCause(exception)
                        .log(RATE_LIMIT_MESSAGE);
                priceFetchMetrics.recordFetchRateLimited(symbol, fetchDuration);
                return Optional.empty();
            }

            log.atError()
                    .addKeyValue(ACTION_KEY, FETCH_PRICE_ACTION)
                    .addKeyValue(SYMBOL_KEY, symbol)
                    .setCause(exception)
                    .log(FAILED_FETCH_PRICE_MESSAGE);
            priceFetchMetrics.recordFetchError(symbol, fetchDuration);
            return Optional.empty();
        }

        Duration fetchDuration = elapsedSince(fetchStartNanos);
        if (response.isEmpty()) {
            priceFetchMetrics.recordFetchFallback(symbol, fetchDuration);
            return Optional.empty();
        }
        priceFetchMetrics.recordFetchSuccess(symbol, fetchDuration);

        try {
            PriceEntity priceEntity = priceMapper.toEntity(response.get(), symbol);
            PriceEntity savedPrice = priceRepository.save(priceEntity);
            priceFetchMetrics.recordSaveSuccess(symbol);
            log.atInfo()
                    .addKeyValue(ACTION_KEY, SAVE_PRICE_ACTION)
                    .addKeyValue(SYMBOL_KEY, savedPrice.getSymbol())
                    .addKeyValue(PRICE_KEY, savedPrice.getPrice())
                    .addKeyValue(FETCHED_AT_KEY, savedPrice.getFetchedAt())
                    .log(SAVED_PRICE_MESSAGE);
            return Optional.of(savedPrice);
        } catch (RuntimeException exception) {
            priceFetchMetrics.recordSaveFailure(symbol);
            log.atError()
                    .addKeyValue(ACTION_KEY, SAVE_PRICE_ACTION)
                    .addKeyValue(SYMBOL_KEY, symbol)
                    .setCause(exception)
                    .log(FAILED_SAVE_PRICE_MESSAGE);
            return Optional.empty();
        }
    }

    private Duration elapsedSince(long startNanos) {
        return Duration.ofNanos(System.nanoTime() - startNanos);
    }
}
