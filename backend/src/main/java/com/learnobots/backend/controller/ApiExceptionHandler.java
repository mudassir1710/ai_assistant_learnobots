package com.learnobots.backend.controller;

import com.learnobots.backend.service.AiRateLimitException;
import com.learnobots.backend.service.AiUnavailableException;
import com.learnobots.backend.service.DuplicateLearnerEmailException;
import com.learnobots.backend.service.ForbiddenException;
import com.learnobots.backend.service.RequestValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Map;
import java.util.NoSuchElementException;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(RequestValidationException.class)
    ResponseEntity<Object> invalid(RequestValidationException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(DuplicateLearnerEmailException.class)
    ResponseEntity<Object> duplicateEmail() {
        return error(HttpStatus.CONFLICT, "A learner with that email already exists.");
    }

    @ExceptionHandler(NoSuchElementException.class)
    ResponseEntity<Object> missing(NoSuchElementException e) {
        if ("Course not found.".equals(e.getMessage())) {
            return error(HttpStatus.NOT_FOUND, "Course not found.");
        }
        return error(HttpStatus.NOT_FOUND, "The requested resource could not be found.");
    }

    @ExceptionHandler(ForbiddenException.class)
    ResponseEntity<Object> forbidden() {
        return error(HttpStatus.FORBIDDEN, "This chat is unavailable. Start a new chat.");
    }

    @ExceptionHandler(AiRateLimitException.class)
    ResponseEntity<Object> rateLimit() {
        return error(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Please wait a moment and try again.");
    }

    @ExceptionHandler(AiUnavailableException.class)
    ResponseEntity<Object> unavailable() {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "The AI service is unavailable right now.");
    }

    // Preserve MVC status and headers (including Allow) without echoing rejected values.
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception e, Object body, HttpHeaders headers,
                                                             HttpStatusCode status, WebRequest request) {
        // FR-29 specifies 400 for both multipart parsing and application-level size checks.
        if (e instanceof MaxUploadSizeExceededException) {
            return error(HttpStatus.BAD_REQUEST, "The file is too large (maximum 10 MB).");
        }
        String message = switch (status.value()) {
            case 404 -> "The requested resource could not be found.";
            case 405 -> "This request method is not allowed.";
            case 413 -> "The file is too large (maximum 10 MB).";
            case 415 -> "Unsupported request format.";
            default -> status.is5xxServerError() ? "The server could not complete the request."
                    : "Invalid request. Please check your input.";
        };
        if (status.is5xxServerError()) log.error("MVC request failed ({})", e.getClass().getSimpleName());
        return ResponseEntity.status(status).headers(headers).cacheControl(CacheControl.noStore())
                .body(Map.of("error", message));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception e) {
        // Database and provider exception chains can contain sensitive values.
        log.error("API request failed ({})", e.getClass().getSimpleName());
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "The server could not complete the request.");
    }

    private ResponseEntity<Object> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(Map.of("error", message));
    }
}
