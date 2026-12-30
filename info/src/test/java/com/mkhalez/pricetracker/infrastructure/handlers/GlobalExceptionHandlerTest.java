package com.mkhalez.pricetracker.infrastructure.handlers;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Min;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;

class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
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
    @SuppressWarnings("unchecked")
    void returnsBadRequestWithViolationErrorsForConstraintViolation() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        Set<ConstraintViolation<PageParams>> violations = validator.validate(new PageParams());
        ConstraintViolationException exception = new ConstraintViolationException(violations);

        ProblemDetail problem = handler.handleConstraintViolation(exception);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(problem.getDetail()).isEqualTo("Validation failed");
        assertThat(problem.getProperties()).containsKey("errors");
        Map<String, String> errors =
                (Map<String, String>) problem.getProperties().get("errors");
        assertThat(errors).containsEntry("page", "page must be greater than or equal to 0");
    }

    @Test
    void logsHttpMethodAndUriForUnexpectedError() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/prices/latest");

        ProblemDetail problem = handler.handleUnexpected(new RuntimeException("boom"), request);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
        assertThat(logAppender.list).hasSize(1);
        ILoggingEvent event = logAppender.list.getFirst();
        Map<String, String> keyValues = event.getKeyValuePairs().stream()
                .collect(Collectors.toMap(keyValue -> keyValue.key, keyValue -> String.valueOf(keyValue.value)));
        assertThat(keyValues)
                .containsEntry("action", "handle unexpected exception")
                .containsEntry("method", "GET")
                .containsEntry("uri", "/api/v1/prices/latest");
        assertThat(event.getFormattedMessage()).isEqualTo("Unexpected error");
    }

    private static class PageParams {
        @Min(value = 0, message = "page must be greater than or equal to 0")
        private int page = -1;
    }
}
