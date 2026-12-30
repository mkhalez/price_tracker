package com.mkhalez.pricetracker.clients;

import java.time.Duration;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class RetryAfterParser {
    private static final String ACTION_KEY = "action";
    private static final String RETRY_AFTER_KEY = "retryAfter";
    private static final String PARSE_RETRY_AFTER_ACTION = "parse Retry-After";
    private static final String NEGATIVE_RETRY_AFTER_MESSAGE = "Retry-After header must not be negative";
    private static final String INVALID_RETRY_AFTER_MESSAGE = "Invalid Retry-After header";

    public Optional<Duration> parse(String retryAfterHeader) {
        if (retryAfterHeader == null || retryAfterHeader.isBlank()) {
            return Optional.empty();
        }

        String value = retryAfterHeader.trim();
        try {
            long seconds = Long.parseLong(value);
            if (seconds < 0) {
                log.atWarn()
                        .addKeyValue(ACTION_KEY, PARSE_RETRY_AFTER_ACTION)
                        .addKeyValue(RETRY_AFTER_KEY, value)
                        .log(NEGATIVE_RETRY_AFTER_MESSAGE);
                return Optional.empty();
            }
            return Optional.of(Duration.ofSeconds(seconds));
        } catch (NumberFormatException exception) {
            log.atWarn()
                    .addKeyValue(ACTION_KEY, PARSE_RETRY_AFTER_ACTION)
                    .addKeyValue(RETRY_AFTER_KEY, value)
                    .setCause(exception)
                    .log(INVALID_RETRY_AFTER_MESSAGE);
            return Optional.empty();
        }
    }
}
