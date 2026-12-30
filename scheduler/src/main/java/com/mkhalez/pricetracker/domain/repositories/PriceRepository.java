package com.mkhalez.pricetracker.domain.repositories;

import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import org.springframework.data.repository.Repository;

public interface PriceRepository extends Repository<PriceEntity, Long> {
    PriceEntity save(PriceEntity entity);
}
