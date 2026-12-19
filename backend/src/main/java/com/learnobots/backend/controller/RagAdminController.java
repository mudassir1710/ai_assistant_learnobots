package com.learnobots.backend.controller;

import com.learnobots.backend.repository.CourseRepository;
import com.learnobots.backend.service.HybridCourseRetriever;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Admin-only tool to see what the retriever finds for a question, and why.
 * Useful for checking that uploaded material can be found before students ask.
 */
@CrossOrigin(origins = "http://localhost:5173")
@RestController
@RequestMapping("/api/admin/rag")
public class RagAdminController {

    public record SearchHit(Long materialId, String title, Integer page,
                            double bm25, double cosine, double score, String preview) {
    }

    private static final int PREVIEW_CHARS = 200;

    private final HybridCourseRetriever retriever;
    private final CourseRepository courseRepository;

    public RagAdminController(HybridCourseRetriever retriever, CourseRepository courseRepository) {
        this.retriever = retriever;
        this.courseRepository = courseRepository;
    }

    @GetMapping("/search")
    public List<SearchHit> search(@RequestParam("courseId") Long courseId,
                                  @RequestParam("q") String question) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("The question must not be empty.");
        }
        if (!courseRepository.existsById(courseId)) {
            throw new NoSuchElementException("Course not found.");
        }
        return retriever.retrieveDetailed(courseId, question).stream()
                .map(h -> new SearchHit(
                        h.passage().resourceId(),
                        h.passage().title(),
                        h.passage().page(),
                        round(h.bm25()),
                        round(h.cosine()),
                        round(h.score()),
                        preview(h.passage().text())))
                .toList();
    }

    private static double round(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    private static String preview(String text) {
        return text.length() <= PREVIEW_CHARS ? text : text.substring(0, PREVIEW_CHARS) + "...";
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> notFound(NoSuchElementException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
    }
}
