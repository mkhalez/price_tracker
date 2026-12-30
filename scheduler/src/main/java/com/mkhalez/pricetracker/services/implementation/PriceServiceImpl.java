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
    private static final String ACTION_KEY = "action";
    private static final String SYMBOL_KEY = "symbol";
    private static final String PRICE_KEY = "price";
    private static final String FETCHED_AT_KEY = "fetchedAt";
    private static final String FETCH_PRICE_ACTION = "fetch price from Binance";
    private static final String SAVE_PRICE_ACTION = "save price";
    private static final String FAILED_FETCH_PRICE_MESSAGE = "Failed to fetch price from Binance";
    private static final String SAVED_PRICE_MESSAGE = "Saved price";
    private static final String FAILED_SAVE_PRICE_MESSAGE = "Failed to save price";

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
                    .addKeyValue(ACTION_KEY, FETCH_PRICE_ACTION)
                    .addKeyValue(SYMBOL_KEY, symbol)
                    .setCause(exception)
                    .log(FAILED_FETCH_PRICE_MESSAGE);
            return Optional.empty();
        }

        try {
            PriceEntity priceEntity = priceMapper.toEntity(response, symbol);
            PriceEntity savedPrice = priceRepository.save(priceEntity);
            log.atInfo()
                    .addKeyValue(ACTION_KEY, SAVE_PRICE_ACTION)
                    .addKeyValue(SYMBOL_KEY, savedPrice.getSymbol())
                    .addKeyValue(PRICE_KEY, savedPrice.getPrice())
                    .addKeyValue(FETCHED_AT_KEY, savedPrice.getFetchedAt())
                    .log(SAVED_PRICE_MESSAGE);
            return Optional.of(savedPrice);
        } catch (RuntimeException exception) {
            log.atError()
                    .addKeyValue(ACTION_KEY, SAVE_PRICE_ACTION)
                    .addKeyValue(SYMBOL_KEY, symbol)
                    .setCause(exception)
                    .log(FAILED_SAVE_PRICE_MESSAGE);
            return Optional.empty();
        }
    }
}
