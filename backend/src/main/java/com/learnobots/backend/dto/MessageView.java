package com.learnobots.backend.dto;

import java.time.LocalDateTime;

public record MessageView(Long id, String role, String content,
                          boolean grounded, LocalDateTime createdAt) {}