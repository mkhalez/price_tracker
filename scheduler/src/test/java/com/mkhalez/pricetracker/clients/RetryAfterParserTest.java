package com.mkhalez.pricetracker.clients;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Duration;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class RetryAfterParserTest {
    private final RetryAfterParser parser = new RetryAfterParser();
    private final Logger logger = (Logger) LoggerFactory.getLogger(RetryAfterParser.class);
    private final ListAppender<ILoggingEvent> logAppender = new ListAppender<>();

    @BeforeEach
    void attachLogAppender() {
        logAppender.start();
        logger.addAppender(logAppender);
    }

    @AfterEach
    void detachLogAppender() {
        logger.detachAppender(logAppender);
    }

    @Test
    void parsesSeconds() {
        assertThat(parser.parse("30")).contains(Duration.ofSeconds(30));
        assertThat(parser.parse(" 30 ")).contains(Duration.ofSeconds(30));
        assertThat(logAppender.list).isEmpty();
    }

    @Test
    void returnsEmptyWithoutLoggingForBlankOrNullValue() {
        assertThat(parser.parse(null)).isEmpty();
        assertThat(parser.parse("  ")).isEmpty();
        assertThat(logAppender.list).isEmpty();
    }

    @Test
    void logsWarningForNegativeValue() {
        assertThat(parser.parse("-5")).isEmpty();

        assertThat(logAppender.list).hasSize(1);
        ILoggingEvent event = logAppender.list.getFirst();
        assertThat(event.getFormattedMessage()).isEqualTo("Retry-After header must not be negative");
        assertThat(keyValues(event))
                .containsEntry("action", "parse Retry-After")
                .containsEntry("retryAfter", "-5");
    }

    @Test
    void logsWarningForInvalidValue() {
        assertThat(parser.parse("not-a-value")).isEmpty();

        assertThat(logAppender.list).hasSize(1);
        ILoggingEvent event = logAppender.list.getFirst();
        assertThat(event.getFormattedMessage()).isEqualTo("Invalid Retry-After header");
        assertThat(keyValues(event))
                .containsEntry("action", "parse Retry-After")
                .containsEntry("retryAfter", "not-a-value");
        assertThat(event.getThrowableProxy()).isNotNull();
        assertThat(event.getThrowableProxy().getClassName()).isEqualTo(NumberFormatException.class.getName());
    }

    private Map<String, String> keyValues(ILoggingEvent event) {
        return event.getKeyValuePairs().stream()
                .collect(Collectors.toMap(keyValue -> keyValue.key, keyValue -> String.valueOf(keyValue.value)));
    }
}
