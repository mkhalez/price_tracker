package com.mkhalez.pricetracker.services.implementation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@ExtendWith(MockitoExtension.class)
class PriceQueryServiceImplTest {
    private static final String SYMBOL = "BNBUSDT";
    private static final Instant FROM = Instant.parse("2026-12-30T23:00:00Z");
    private static final Instant TO = Instant.parse("2026-12-31T01:00:00Z");

    @Mock
    private PriceRepository priceRepository;

    @Mock
    private PriceQueryMetrics priceQueryMetrics;

    private final PriceResponseMapper priceMapper = Mappers.getMapper(PriceResponseMapper.class);

    private PriceQueryServiceImpl priceQueryService;

    @BeforeEach
    void setUp() {
        PriceProperties properties = new PriceProperties();
        properties.setSymbol(SYMBOL);
        priceQueryService = new PriceQueryServiceImpl(priceRepository, priceMapper, properties, priceQueryMetrics);
    }

    @Test
    void returnsLatestPrice() {
        when(priceRepository.findTopBySymbolOrderByFetchedAtDesc(SYMBOL))
                .thenReturn(Optional.of(entity("461.69671752", Instant.parse("2026-12-30T12:00:00Z"))));

        PriceResponse response = priceQueryService.getLatestPrice();

        assertThat(response.getSymbol()).isEqualTo(SYMBOL);
        assertThat(response.getPrice()).isEqualByComparingTo("461.69671752");
        assertThat(response.getFetchedAt()).isEqualTo("2026-12-30T12:00:00Z");
        verify(priceQueryMetrics).recordSuccess("latest");
    }

    @Test
    void throwsNotFoundWhenLatestPriceIsMissing() {
        when(priceRepository.findTopBySymbolOrderByFetchedAtDesc(SYMBOL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> priceQueryService.getLatestPrice())
                .isInstanceOf(PriceNotFoundException.class)
                .hasMessageContaining(SYMBOL);
        verify(priceQueryMetrics).recordNotFound("latest");
    }

    @Test
    void returnsAveragePrice() {
        when(priceRepository.findAveragePrice(SYMBOL, FROM, TO)).thenReturn(new BigDecimal("200.5"));

        AveragePriceResponse response = priceQueryService.getAveragePrice(FROM, TO);

        assertThat(response.getAveragePrice()).isEqualByComparingTo("200.5");
    }

    @Test
    void throwsNotFoundWhenNoPricesForAverage() {
        when(priceRepository.findAveragePrice(SYMBOL, FROM, TO)).thenReturn(null);

        assertThatThrownBy(() -> priceQueryService.getAveragePrice(FROM, TO))
                .isInstanceOf(PriceNotFoundException.class);
    }

    @Test
    void returnsPricePageOrderedByFetchedAtDesc() {
        PageImpl<PriceEntity> page = new PageImpl<>(
                List.of(
                        entity("300", Instant.parse("2026-12-30T23:00:30Z")),
                        entity("200", Instant.parse("2026-12-30T23:00:00Z"))),
                PageRequest.of(0, 2),
                3);
        when(priceRepository.findBySymbolAndFetchedAtBetween(eq(SYMBOL), eq(FROM), eq(TO), any(Pageable.class)))
                .thenReturn(page);

        PricePageResponse response = priceQueryService.getPrices(FROM, TO, 0, 2);

        assertThat(response.getItems())
                .extracting(PriceResponse::getFetchedAt)
                .containsExactly("2026-12-30T23:00:30Z", "2026-12-30T23:00:00Z");
        assertThat(response.getPage()).isEqualTo(0);
        assertThat(response.getSize()).isEqualTo(2);
        assertThat(response.getTotalElements()).isEqualTo(3);
        assertThat(response.isHasNext()).isTrue();

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(priceRepository).findBySymbolAndFetchedAtBetween(eq(SYMBOL), eq(FROM), eq(TO), pageableCaptor.capture());
        Pageable pageable = pageableCaptor.getValue();
        assertThat(pageable.getPageNumber()).isEqualTo(0);
        assertThat(pageable.getPageSize()).isEqualTo(2);
        Sort.Order order = pageable.getSort().getOrderFor("fetchedAt");
        assertThat(order).isNotNull();
        assertThat(order.getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void returnsUpwardTrendWithUtcDates() {
        when(priceRepository.findBySymbolAndFetchedAtBetweenOrderByFetchedAtAsc(SYMBOL, FROM, TO))
                .thenReturn(List.of(entity("100", FROM), entity("150", TO)));

        TrendResponse response = priceQueryService.getTrend(FROM, TO);

        assertThat(response.getSymbol()).isEqualTo(SYMBOL);
        assertThat(response.getStartDate()).isEqualTo("2026-12-30");
        assertThat(response.getEndDate()).isEqualTo("2026-12-31");
        assertThat(response.getTrend()).isEqualTo(PriceTrend.UPWARD);
        verify(priceQueryMetrics).recordSuccess("trend");
    }

    @Test
    void returnsDownwardTrend() {
        when(priceRepository.findBySymbolAndFetchedAtBetweenOrderByFetchedAtAsc(SYMBOL, FROM, TO))
                .thenReturn(List.of(entity("200", FROM), entity("100", TO)));

        TrendResponse response = priceQueryService.getTrend(FROM, TO);

        assertThat(response.getTrend()).isEqualTo(PriceTrend.DOWNWARD);
    }

    @Test
    void returnsFlatTrendForEqualPricesAndSingleRecord() {
        when(priceRepository.findBySymbolAndFetchedAtBetweenOrderByFetchedAtAsc(SYMBOL, FROM, TO))
                .thenReturn(List.of(entity("100", FROM), entity("100.00", TO)));

        assertThat(priceQueryService.getTrend(FROM, TO).getTrend()).isEqualTo(PriceTrend.FLAT);

        when(priceRepository.findBySymbolAndFetchedAtBetweenOrderByFetchedAtAsc(SYMBOL, FROM, TO))
                .thenReturn(List.of(entity("100", FROM)));

        assertThat(priceQueryService.getTrend(FROM, TO).getTrend()).isEqualTo(PriceTrend.FLAT);
    }

    @Test
    void throwsNotFoundWhenNoPricesForTrend() {
        when(priceRepository.findBySymbolAndFetchedAtBetweenOrderByFetchedAtAsc(SYMBOL, FROM, TO))
                .thenReturn(List.of());

        assertThatThrownBy(() -> priceQueryService.getTrend(FROM, TO)).isInstanceOf(PriceNotFoundException.class);
        verify(priceQueryMetrics).recordNotFound("trend");
    }

    @Test
    void rejectsRangeWhenFromIsAfterTo() {
        assertThatThrownBy(() -> priceQueryService.getAveragePrice(TO, FROM))
                .isInstanceOf(InvalidPriceRangeException.class);
        assertThatThrownBy(() -> priceQueryService.getPrices(TO, FROM, 0, 20))
                .isInstanceOf(InvalidPriceRangeException.class);
        assertThatThrownBy(() -> priceQueryService.getTrend(TO, FROM)).isInstanceOf(InvalidPriceRangeException.class);

        verifyNoInteractions(priceRepository);
        verify(priceQueryMetrics).recordInvalidRange("average");
        verify(priceQueryMetrics).recordInvalidRange("prices");
        verify(priceQueryMetrics).recordInvalidRange("trend");
    }

    private PriceEntity entity(String price, Instant fetchedAt) {
        return new PriceEntity(null, SYMBOL, new BigDecimal(price), fetchedAt);
    }
}
