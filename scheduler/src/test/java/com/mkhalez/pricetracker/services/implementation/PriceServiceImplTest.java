package com.mkhalez.pricetracker.services.implementation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.mkhalez.pricetracker.clients.BinanceClient;
import com.mkhalez.pricetracker.clients.dto.BinanceAvgPriceResponse;
import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import com.mkhalez.pricetracker.domain.repositories.PriceRepository;
import com.mkhalez.pricetracker.mapper.PriceMapper;
import com.mkhalez.pricetracker.properties.BinanceProperties;
import java.math.BigDecimal;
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
import org.springframework.web.client.ResourceAccessException;

@ExtendWith(MockitoExtension.class)
class PriceServiceImplTest {
    private static final String SYMBOL = "BNBUSDT";
    private static final long CLOSE_TIME = 1798640310065L;

    @Mock
    private BinanceClient binanceClient;

    @Mock
    private PriceRepository priceRepository;

    private final PriceMapper priceMapper = Mappers.getMapper(PriceMapper.class);

    private PriceServiceImpl priceService;

    @BeforeEach
    void setUp() {
        BinanceProperties properties = new BinanceProperties();
        properties.setSymbol(SYMBOL);
        properties.setPollInterval(Duration.ofSeconds(30));
        priceService = new PriceServiceImpl(binanceClient, priceRepository, priceMapper, properties);
    }

    @Test
    void mapsClientResponseAndSavesPrice() {
        when(binanceClient.getAvgPrice(SYMBOL)).thenReturn(response());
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
    }

    @Test
    void returnsEmptyAndDoesNotSaveWhenBinanceRequestFails() {
        when(binanceClient.getAvgPrice(SYMBOL)).thenThrow(new ResourceAccessException("Binance timeout"));

        Optional<PriceEntity> result = priceService.fetchAndSaveCurrentPrice();

        assertThat(result).isEmpty();
        verify(priceRepository, never()).save(any());
    }

    @Test
    void returnsEmptyWhenSavingPriceFails() {
        when(binanceClient.getAvgPrice(SYMBOL)).thenReturn(response());
        when(priceRepository.save(any(PriceEntity.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate price"));

        Optional<PriceEntity> result = priceService.fetchAndSaveCurrentPrice();

        assertThat(result).isEmpty();
        verify(priceRepository).save(any(PriceEntity.class));
    }

    private BinanceAvgPriceResponse response() {
        BinanceAvgPriceResponse response = new BinanceAvgPriceResponse();
        response.setMins(5);
        response.setPrice(new BigDecimal("461.69671752"));
        response.setCloseTime(CLOSE_TIME);
        return response;
    }
}
