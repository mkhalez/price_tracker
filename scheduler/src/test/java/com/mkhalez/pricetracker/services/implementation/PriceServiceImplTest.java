package com.mkhalez.pricetracker.services.implementation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.mkhalez.pricetracker.clients.BinancePriceGateway;
import com.mkhalez.pricetracker.clients.BinanceRateLimiter;
import com.mkhalez.pricetracker.clients.RetryAfterParser;
import com.mkhalez.pricetracker.clients.dto.BinanceAvgPriceResponse;
import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import com.mkhalez.pricetracker.domain.repositories.PriceRepository;
import com.mkhalez.pricetracker.infrastructure.metrics.PriceFetchMetrics;
import com.mkhalez.pricetracker.mapper.PriceMapper;
import com.mkhalez.pricetracker.properties.BinanceProperties;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;

@ExtendWith(MockitoExtension.class)
class PriceServiceImplTest {
    private static final String SYMBOL = "BNBUSDT";
    private static final long CLOSE_TIME = 1798640310065L;
    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");
    private static final int TOO_MANY_REQUESTS_STATUS = 429;
    private static final int IP_BANNED_STATUS = 418;

    @Mock
    private BinancePriceGateway binancePriceGateway;

    @Mock
    private PriceRepository priceRepository;

    @Mock
    private Clock clock;

    @Mock
    private PriceFetchMetrics priceFetchMetrics;

    private final PriceMapper priceMapper = Mappers.getMapper(PriceMapper.class);

    private BinanceRateLimiter rateLimiter;

    private PriceServiceImpl priceService;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(NOW);
        rateLimiter = new BinanceRateLimiter(clock, new RetryAfterParser());
        BinanceProperties properties = new BinanceProperties();
        properties.setSymbol(SYMBOL);
        properties.setPollInterval(Duration.ofSeconds(30));
        priceService = new PriceServiceImpl(
                binancePriceGateway, priceRepository, priceMapper, properties, rateLimiter, priceFetchMetrics);
    }

    @Test
    void mapsClientResponseAndSavesPrice() {
        when(binancePriceGateway.fetchAvgPrice(SYMBOL)).thenReturn(Optional.of(response()));
        when(priceRepository.save(any(PriceEntity.class))).thenAnswer(invocation -> {
            PriceEntity entity = invocation.getArgument(0);
            entity.setId(1L);
            return entity;
        });

        Optional<PriceEntity> result = priceService.fetchAndSaveCurrentPrice();

        ArgumentCaptor<PriceEntity> captor = ArgumentCaptor.forClass(PriceEntity.class);
        verify(priceRepository).save(captor.capture());
        PriceEntity saved = captor.getValue();
        assertThat(saved.getSymbol()).isEqualTo(SYMBOL);
        assertThat(saved.getPrice()).isEqualByComparingTo("461.69671752");
        assertThat(saved.getFetchedAt()).isEqualTo(Instant.ofEpochMilli(CLOSE_TIME));
        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo(1L);
        verify(priceFetchMetrics).recordFetchSuccess(eq(SYMBOL), any(Duration.class));
        verify(priceFetchMetrics).recordSaveSuccess(SYMBOL);
    }

    @Test
    void returnsEmptyAndDoesNotSaveWhenGatewayFallbackReturnsEmpty() {
        when(binancePriceGateway.fetchAvgPrice(SYMBOL)).thenReturn(Optional.empty());

        Optional<PriceEntity> result = priceService.fetchAndSaveCurrentPrice();

        assertThat(result).isEmpty();
        assertThat(rateLimiter.isBlocked()).isFalse();
        verify(priceRepository, never()).save(any());
        verify(priceFetchMetrics).recordFetchFallback(eq(SYMBOL), any(Duration.class));
    }

    @Test
    void returnsEmptyAndDoesNotSaveWhenBinanceRequestFails() {
        when(binancePriceGateway.fetchAvgPrice(SYMBOL)).thenThrow(new ResourceAccessException("Binance timeout"));

        Optional<PriceEntity> result = priceService.fetchAndSaveCurrentPrice();

        assertThat(result).isEmpty();
        assertThat(rateLimiter.isBlocked()).isFalse();
        verify(priceRepository, never()).save(any());
        verify(priceFetchMetrics).recordFetchError(eq(SYMBOL), any(Duration.class));
    }

    @Test
    void returnsEmptyWhenSavingPriceFails() {
        when(binancePriceGateway.fetchAvgPrice(SYMBOL)).thenReturn(Optional.of(response()));
        when(priceRepository.save(any(PriceEntity.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate price"));

        Optional<PriceEntity> result = priceService.fetchAndSaveCurrentPrice();

        assertThat(result).isEmpty();
        verify(priceRepository).save(any(PriceEntity.class));
        verify(priceFetchMetrics).recordSaveFailure(SYMBOL);
    }

    @Test
    void skipsBinanceRequestWhileRateLimited() {
        rateLimiter.blockFor(Duration.ofSeconds(30));

        Optional<PriceEntity> result = priceService.fetchAndSaveCurrentPrice();

        assertThat(result).isEmpty();
        verifyNoInteractions(binancePriceGateway, priceRepository);
        verify(priceFetchMetrics).recordFetchSkipped(SYMBOL);
    }

    @Test
    void blocksOnTooManyRequestsAndResumesAfterRetryAfterExpires() {
        when(binancePriceGateway.fetchAvgPrice(SYMBOL)).thenThrow(rateLimitException(TOO_MANY_REQUESTS_STATUS, "30"));

        assertThat(priceService.fetchAndSaveCurrentPrice()).isEmpty();
        assertThat(rateLimiter.getBlockedUntil()).isEqualTo(NOW.plusSeconds(30));
        verify(binancePriceGateway).fetchAvgPrice(SYMBOL);
        verify(priceRepository, never()).save(any());
        verify(priceFetchMetrics).recordFetchRateLimited(eq(SYMBOL), any(Duration.class));

        assertThat(priceService.fetchAndSaveCurrentPrice()).isEmpty();
        verify(binancePriceGateway, times(1)).fetchAvgPrice(SYMBOL);

        when(clock.instant()).thenReturn(NOW.plusSeconds(31));
        doReturn(Optional.of(response())).when(binancePriceGateway).fetchAvgPrice(SYMBOL);
        when(priceRepository.save(any(PriceEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(priceService.fetchAndSaveCurrentPrice()).isPresent();
        verify(binancePriceGateway, times(2)).fetchAvgPrice(SYMBOL);
        verify(priceRepository).save(any(PriceEntity.class));
    }

    @Test
    void blocksOnIpBanAndUsesFallbackWhenRetryAfterMissing() {
        when(binancePriceGateway.fetchAvgPrice(SYMBOL)).thenThrow(rateLimitException(IP_BANNED_STATUS, null));

        assertThat(priceService.fetchAndSaveCurrentPrice()).isEmpty();

        assertThat(rateLimiter.getBlockedUntil()).isEqualTo(NOW.plusSeconds(60));
        verify(binancePriceGateway).fetchAvgPrice(SYMBOL);
        verify(priceRepository, never()).save(any());
        verify(priceFetchMetrics).recordFetchRateLimited(eq(SYMBOL), any(Duration.class));
    }

    private HttpClientErrorException rateLimitException(int status, String retryAfter) {
        HttpHeaders headers = new HttpHeaders();
        if (retryAfter != null) {
            headers.set(HttpHeaders.RETRY_AFTER, retryAfter);
        }
        return HttpClientErrorException.create(
                HttpStatusCode.valueOf(status), "Rate limited", headers, new byte[0], null);
    }

    private BinanceAvgPriceResponse response() {
        BinanceAvgPriceResponse response = new BinanceAvgPriceResponse();
        response.setMins(5);
        response.setPrice(new BigDecimal("461.69671752"));
        response.setCloseTime(CLOSE_TIME);
        return response;
    }
}
