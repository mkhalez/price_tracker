package com.mkhalez.pricetracker.mapper;

import com.mkhalez.pricetracker.clients.dto.BinanceAvgPriceResponse;
import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import com.mkhalez.pricetracker.infrastructure.dto.responses.PriceResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

@Mapper(componentModel = PriceMapper.SPRING_COMPONENT_MODEL)
public interface PriceMapper {
    String SPRING_COMPONENT_MODEL = "spring";
    String ID_PROPERTY = "id";
    String SYMBOL_PROPERTY = "symbol";
    String PRICE_PROPERTY = "price";
    String RESPONSE_PRICE_PROPERTY = "response.price";
    String RESPONSE_CLOSE_TIME_PROPERTY = "response.closeTime";
    String FETCHED_AT_PROPERTY = "fetchedAt";
    String INSTANT_FROM_EPOCH_MILLI = "instantFromEpochMilli";
    String NORMALIZE_AMOUNT = "normalizeAmount";
    String FORMAT_FETCHED_AT = "formatFetchedAt";
    String FETCHED_AT_PATTERN = "yyyy-MM-dd'T'HH:mm:ss'Z'";
    int ZERO_SCALE = 0;
    DateTimeFormatter FETCHED_AT_FORMATTER =
            DateTimeFormatter.ofPattern(FETCHED_AT_PATTERN).withZone(ZoneOffset.UTC);

    @Mapping(target = ID_PROPERTY, ignore = true)
    @Mapping(target = SYMBOL_PROPERTY, source = SYMBOL_PROPERTY)
    @Mapping(target = PRICE_PROPERTY, source = RESPONSE_PRICE_PROPERTY)
    @Mapping(
            target = FETCHED_AT_PROPERTY,
            source = RESPONSE_CLOSE_TIME_PROPERTY,
            qualifiedByName = INSTANT_FROM_EPOCH_MILLI)
    PriceEntity toEntity(BinanceAvgPriceResponse response, String symbol);

    @Mapping(target = PRICE_PROPERTY, source = PRICE_PROPERTY, qualifiedByName = NORMALIZE_AMOUNT)
    @Mapping(target = FETCHED_AT_PROPERTY, source = FETCHED_AT_PROPERTY, qualifiedByName = FORMAT_FETCHED_AT)
    PriceResponse toResponse(PriceEntity entity);

    List<PriceResponse> toResponses(List<PriceEntity> entities);

    @Named(INSTANT_FROM_EPOCH_MILLI)
    default Instant mapCloseTime(long closeTime) {
        return Instant.ofEpochMilli(closeTime);
    }

    @Named(NORMALIZE_AMOUNT)
    default BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null) {
            return null;
        }
        BigDecimal stripped = amount.stripTrailingZeros();
        return stripped.scale() < ZERO_SCALE ? stripped.setScale(ZERO_SCALE) : stripped;
    }

    @Named(FORMAT_FETCHED_AT)
    default String formatFetchedAt(Instant fetchedAt) {
        return FETCHED_AT_FORMATTER.format(fetchedAt);
    }
}
