package com.learnobots.backend.service;

public final class AiUnavailableException extends IllegalStateException {
    public AiUnavailableException(String message) {
        super(message);
    }
}
