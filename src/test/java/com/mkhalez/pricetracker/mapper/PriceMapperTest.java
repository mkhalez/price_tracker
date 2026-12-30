package com.mkhalez.pricetracker.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.mkhalez.pricetracker.clients.dto.BinanceAvgPriceResponse;
import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import java.math.BigDecimal;
import java.time.Instant;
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
}
