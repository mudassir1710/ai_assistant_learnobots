package com.learnobots.backend.service;

public record RetrievedPassage(
        Long resourceId,
        String title,
        Integer page,
        String text
) {}