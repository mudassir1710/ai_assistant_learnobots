package com.learnobots.backend.service;

// Only for user-facing validation messages without input values or exception details.
public final class RequestValidationException extends IllegalArgumentException {
    public RequestValidationException(String message) {
        super(message);
    }
}
