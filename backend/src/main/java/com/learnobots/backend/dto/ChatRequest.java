package com.learnobots.backend.dto;

public record ChatRequest(
    Long courseId,
    String message,
    Long sessionId,
    Long learnerId
) {}