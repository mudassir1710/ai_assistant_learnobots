package com.learnobots.backend.service;

import com.learnobots.backend.entity.Material;
import com.learnobots.backend.entity.MaterialChunk;
import com.learnobots.backend.repository.MaterialChunkRepository;
import com.learnobots.backend.repository.MaterialRepository;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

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
        Set<String> words = new LinkedHashSet<>();
        for (String w : question.toLowerCase().split("[^a-z0-9_]+")) {
            if (w.length() >= 3 && !STOP_WORDS.contains(w)) {
                words.add(w);
            }
        }
        if (words.isEmpty()) {
            return List.of();
        }

        List<MaterialChunk> chunks = chunkRepository.findByCourseId(courseId);
        if (chunks.isEmpty()) {
            return List.of();
        }

        record Scored(MaterialChunk chunk, int score) {}
        List<Scored> scored = new ArrayList<>();
        for (MaterialChunk c : chunks) {
            String text = c.getText().toLowerCase();
            int score = 0;
            for (String w : words) {
                score += Math.min(count(text, w), 5);
            }
            if (score > 0) {
                scored.add(new Scored(c, score));
            }
        }
        scored.sort((a, b) -> Integer.compare(b.score(), a.score()));

        List<Scored> top = scored.stream().limit(MAX_PASSAGES).toList();
        Map<Long, String> titles = materialRepository.findAllById(
                        top.stream().map(s -> s.chunk().getMaterialId()).distinct().toList())
                .stream().collect(Collectors.toMap(Material::getId, Material::getTitle));

        return top.stream()
                .map(s -> new RetrievedPassage(
                        s.chunk().getMaterialId(),
                        titles.getOrDefault(s.chunk().getMaterialId(), "Material"),
                        s.chunk().getPage(),
                        s.chunk().getText()))
                .toList();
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