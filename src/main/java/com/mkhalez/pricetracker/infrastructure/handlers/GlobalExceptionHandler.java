package com.mkhalez.pricetracker.infrastructure.handlers;

import com.mkhalez.pricetracker.infrastructure.exceptions.InvalidPriceRangeException;
import com.mkhalez.pricetracker.infrastructure.exceptions.PriceNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final String DEFAULT_ERROR_MESSAGE = "invalid";
    private static final String VALIDATION_FAILED_MESSAGE = "Validation failed";
    private static final String ERRORS_PROPERTY = "errors";
    private static final String INTERNAL_SERVER_ERROR_MESSAGE = "Internal server error";
    private static final String ACTION_KEY = "action";
    private static final String HANDLE_UNEXPECTED_EXCEPTION_ACTION = "handle unexpected exception";
    private static final String METHOD_KEY = "method";
    private static final String URI_KEY = "uri";
    private static final String UNEXPECTED_ERROR_MESSAGE = "Unexpected error";

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = exception.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        error -> Objects.requireNonNullElse(error.getDefaultMessage(), DEFAULT_ERROR_MESSAGE),
                        (first, second) -> first));
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, VALIDATION_FAILED_MESSAGE);
        problem.setProperty(ERRORS_PROPERTY, errors);
        return handleExceptionInternal(exception, problem, headers, status, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException exception) {
        Map<String, String> errors = exception.getConstraintViolations().stream()
                .collect(Collectors.toMap(
                        violation -> violation.getPropertyPath().toString(),
                        violation -> Objects.requireNonNullElse(violation.getMessage(), DEFAULT_ERROR_MESSAGE),
                        (first, second) -> first));
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, VALIDATION_FAILED_MESSAGE);
        problem.setProperty(ERRORS_PROPERTY, errors);
        return problem;
    }

    @ExceptionHandler(PriceNotFoundException.class)
    public ProblemDetail handlePriceNotFound(PriceNotFoundException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(InvalidPriceRangeException.class)
    public ProblemDetail handleInvalidPriceRange(InvalidPriceRangeException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception exception, HttpServletRequest request) {
        log.atError()
                .addKeyValue(ACTION_KEY, HANDLE_UNEXPECTED_EXCEPTION_ACTION)
                .addKeyValue(METHOD_KEY, request.getMethod())
                .addKeyValue(URI_KEY, request.getRequestURI())
                .setCause(exception)
                .log(UNEXPECTED_ERROR_MESSAGE);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, INTERNAL_SERVER_ERROR_MESSAGE);
    }
}
