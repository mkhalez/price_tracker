package com.mkhalez.pricetracker.services.implementation;

import com.mkhalez.pricetracker.clients.BinanceClient;
import com.mkhalez.pricetracker.clients.dto.BinanceAvgPriceResponse;
import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import com.mkhalez.pricetracker.domain.repositories.PriceRepository;
import com.mkhalez.pricetracker.mapper.PriceMapper;
import com.mkhalez.pricetracker.properties.BinanceProperties;
import com.mkhalez.pricetracker.services.PriceService;
import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@AllArgsConstructor
public class PriceServiceImpl implements PriceService {
    private final BinanceClient binanceClient;
    private final PriceRepository priceRepository;
    private final PriceMapper priceMapper;
    private final BinanceProperties binanceProperties;

    @Override
    public Optional<PriceEntity> fetchAndSaveCurrentPrice() {
        String symbol = binanceProperties.getSymbol();

        BinanceAvgPriceResponse response;
        try {
            response = binanceClient.getAvgPrice(symbol);
        } catch (RuntimeException exception) {
            log.atError()
                    .addKeyValue("action", "fetch price from Binance")
                    .addKeyValue("symbol", symbol)
                    .setCause(exception)
                    .log("Failed to fetch price from Binance");
            return Optional.empty();
        }

        try {
            PriceEntity priceEntity = priceMapper.toEntity(response, symbol);
            PriceEntity savedPrice = priceRepository.save(priceEntity);
            log.atInfo()
                    .addKeyValue("action", "save price")
                    .addKeyValue("symbol", savedPrice.getSymbol())
                    .addKeyValue("price", savedPrice.getPrice())
                    .addKeyValue("fetchedAt", savedPrice.getFetchedAt())
                    .log("Saved price");
            return Optional.of(savedPrice);
        } catch (RuntimeException exception) {
            log.atError()
                    .addKeyValue("action", "save price")
                    .addKeyValue("symbol", symbol)
                    .setCause(exception)
                    .log("Failed to save price");
            return Optional.empty();
        }
    }
}
