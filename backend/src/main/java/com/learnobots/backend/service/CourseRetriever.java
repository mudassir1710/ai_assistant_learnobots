package com.learnobots.backend.service;

import java.util.List;

public interface CourseRetriever {
    List<RetrievedPassage> retrieve(Long courseId, String question);
}