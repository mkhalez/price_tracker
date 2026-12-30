package com.mkhalez.pricetracker.mapper;

import com.mkhalez.pricetracker.clients.dto.BinanceAvgPriceResponse;
import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import java.time.Instant;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

@Mapper(componentModel = "spring")
public interface PriceMapper {
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "symbol", source = "symbol")
    @Mapping(target = "price", source = "response.price")
    @Mapping(target = "fetchedAt", source = "response.closeTime", qualifiedByName = "instantFromEpochMilli")
    PriceEntity toEntity(BinanceAvgPriceResponse response, String symbol);

    @Named("instantFromEpochMilli")
    default Instant mapCloseTime(long closeTime) {
        return Instant.ofEpochMilli(closeTime);
    }
}
