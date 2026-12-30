package com.mkhalez.pricetracker.mapper;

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

@Mapper(componentModel = "spring")
public interface PriceResponseMapper {
    String FETCHED_AT_PATTERN = "yyyy-MM-dd'T'HH:mm:ss'Z'";
    int ZERO_SCALE = 0;
    DateTimeFormatter FETCHED_AT_FORMATTER =
            DateTimeFormatter.ofPattern(FETCHED_AT_PATTERN).withZone(ZoneOffset.UTC);

    @Mapping(target = "price", source = "price", qualifiedByName = "normalizeAmount")
    @Mapping(target = "fetchedAt", source = "fetchedAt", qualifiedByName = "formatFetchedAt")
    PriceResponse toResponse(PriceEntity entity);

    List<PriceResponse> toResponses(List<PriceEntity> entities);

    @Named("normalizeAmount")
    default BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null) {
            return null;
        }
        BigDecimal stripped = amount.stripTrailingZeros();
        return stripped.scale() < ZERO_SCALE ? stripped.setScale(ZERO_SCALE) : stripped;
    }

    @Named("formatFetchedAt")
    default String formatFetchedAt(Instant fetchedAt) {
        return FETCHED_AT_FORMATTER.format(fetchedAt);
    }
}
