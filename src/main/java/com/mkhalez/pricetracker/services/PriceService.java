package com.mkhalez.pricetracker.services;

import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import java.util.Optional;

public interface PriceService {
    Optional<PriceEntity> fetchAndSaveCurrentPrice();
}
