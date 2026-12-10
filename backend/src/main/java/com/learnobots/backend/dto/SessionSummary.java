package com.learnobots.backend.dto;

import java.time.LocalDateTime;

public record SessionSummary(Long id, Long courseId, LocalDateTime createdAt) {}