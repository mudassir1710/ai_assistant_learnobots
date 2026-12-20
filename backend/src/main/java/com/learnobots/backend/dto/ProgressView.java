package com.learnobots.backend.dto;

import java.time.LocalDateTime;

public record ProgressView(Long learnerId, Long courseId, Long materialId, String status, LocalDateTime updatedAt) {}
