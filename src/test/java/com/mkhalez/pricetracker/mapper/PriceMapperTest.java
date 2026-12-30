package com.mkhalez.pricetracker.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.mkhalez.pricetracker.clients.dto.BinanceAvgPriceResponse;
import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import com.mkhalez.pricetracker.infrastructure.dto.responses.PriceResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class PriceMapperTest {
    private final PriceMapper priceMapper = Mappers.getMapper(PriceMapper.class);

    @Test
    void mapsResponseToEntity() {
        BinanceAvgPriceResponse response = new BinanceAvgPriceResponse();
        response.setMins(5);
        response.setPrice(new BigDecimal("461.69671752"));
        response.setCloseTime(1798640310065L);

        PriceEntity entity = priceMapper.toEntity(response, "BNBUSDT");

        assertThat(entity.getId()).isNull();
        assertThat(entity.getSymbol()).isEqualTo("BNBUSDT");
        assertThat(entity.getPrice()).isEqualByComparingTo("461.69671752");
        assertThat(entity.getFetchedAt()).isEqualTo(Instant.ofEpochMilli(1798640310065L));
    }

    @Test
    void mapsEntityToResponseWithUtcFetchedAtWithoutFractionalSeconds() {
        PriceEntity entity = new PriceEntity(
                1L, "BNBUSDT", new BigDecimal("461.696717520000000000"), Instant.parse("2026-12-30T12:00:00.789Z"));

        PriceResponse response = priceMapper.toResponse(entity);

        assertThat(response.getSymbol()).isEqualTo("BNBUSDT");
        assertThat(response.getPrice().toPlainString()).isEqualTo("461.69671752");
        assertThat(response.getFetchedAt()).isEqualTo("2026-12-30T12:00:00Z");
    }

    @Test
    void mapsEntityListToResponseList() {
        PriceEntity first =
                new PriceEntity(1L, "BNBUSDT", new BigDecimal("100"), Instant.parse("2026-12-30T12:00:00Z"));
        PriceEntity second =
                new PriceEntity(2L, "BNBUSDT", new BigDecimal("200"), Instant.parse("2026-12-30T12:00:30Z"));

        List<PriceResponse> responses = priceMapper.toResponses(List.of(first, second));

        assertThat(responses)
                .extracting(PriceResponse::getFetchedAt)
                .containsExactly("2026-12-30T12:00:00Z", "2026-12-30T12:00:30Z");
    }
}
