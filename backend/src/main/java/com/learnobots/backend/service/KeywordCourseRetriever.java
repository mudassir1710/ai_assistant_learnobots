package com.learnobots.backend.service;

import com.learnobots.backend.repository.MaterialChunkRepository;
import com.learnobots.backend.repository.MaterialRepository;
import org.springframework.stereotype.Component;

import java.util.*;

// The first, plain word-overlap retriever. HybridCourseRetriever is used instead; this one is kept
// as a simple fallback and as a reference for comparison.
@Component
public class KeywordCourseRetriever implements CourseRetriever {

    private static final int MAX_PASSAGES = 3;

    private static final Set<String> STOP_WORDS = Set.of(
            "the", "and", "for", "are", "but", "not", "you", "what", "how", "why", "when",
            "where", "which", "who", "does", "did", "can", "could", "would", "should",
            "this", "that", "with", "from", "about", "into", "your", "have", "has", "had",
            "was", "were", "give", "tell", "show", "explain", "please", "example",
            "short", "one", "mean", "means");

    private final MaterialChunkRepository chunkRepository;
    private final MaterialRepository materialRepository;

    public KeywordCourseRetriever(MaterialChunkRepository chunkRepository,
                                  MaterialRepository materialRepository) {
        this.chunkRepository = chunkRepository;
        this.materialRepository = materialRepository;
    }

    @Override
    public List<RetrievedPassage> retrieve(Long courseId, String question) {
        if (courseId == null || question == null || question.isBlank()) return List.of();
        Set<String> words = new LinkedHashSet<>();
        for (String w : question.toLowerCase().split("[^a-z0-9_]+")) {
            if (w.length() >= 3 && !STOP_WORDS.contains(w)) {
                words.add(w);
            }
        }
        if (words.isEmpty()) {
            return List.of();
        }

        var chunks = IndexedPassage.load(courseId, chunkRepository, materialRepository);
        if (chunks.isEmpty()) {
            return List.of();
        }

        record Scored(RetrievedPassage passage, int score) {}
        List<Scored> scored = new ArrayList<>();
        for (var indexed : chunks) {
            String text = indexed.passage().text().toLowerCase();
            int score = 0;
            for (String w : words) {
                score += Math.min(count(text, w), 5);
            }
            if (score > 0) {
                scored.add(new Scored(indexed.passage(), score));
            }
        }
        scored.sort((a, b) -> Integer.compare(b.score(), a.score()));

        return scored.stream().limit(MAX_PASSAGES).map(Scored::passage).toList();
    }

    private int count(String text, String word) {
        int n = 0;
        int from = 0;
        while ((from = text.indexOf(word, from)) >= 0) {
            n++;
            from += word.length();
        }
        return n;
    }
}