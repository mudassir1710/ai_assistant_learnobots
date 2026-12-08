package com.learnobots.backend.service;

import org.springframework.stereotype.Component;

import java.util.List;

// Temporary stub until the RAG teammate provides a real CourseRetriever.
// DELETE this file when the real implementation is added.
@Component
public class EmptyCourseRetriever implements CourseRetriever {

    @Override
    public List<RetrievedPassage> retrieve(Long courseId, String question) {
        return List.of();
    }
}