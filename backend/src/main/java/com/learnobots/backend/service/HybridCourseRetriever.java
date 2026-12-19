package com.learnobots.backend.service;

import com.learnobots.backend.entity.Material;
import com.learnobots.backend.entity.MaterialChunk;
import com.learnobots.backend.rag.HashingEmbedder;
import com.learnobots.backend.rag.HybridRanker;
import com.learnobots.backend.rag.VectorCodec;
import com.learnobots.backend.repository.MaterialChunkRepository;
import com.learnobots.backend.repository.MaterialRepository;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Finds the passages of one course that best answer a question.
 * Keyword ranking (BM25) and vector similarity are combined, and near-duplicate
 * passages are dropped. See the rag package for the details of each step.
 */
@Component
@Primary
public class HybridCourseRetriever implements CourseRetriever {

    /** A passage with the scores that put it there (used by the admin search screen). */
    public record Hit(RetrievedPassage passage, double bm25, double cosine, double score) {
    }

    private final MaterialChunkRepository chunkRepository;
    private final MaterialRepository materialRepository;
    private final HybridRanker ranker;

    public HybridCourseRetriever(MaterialChunkRepository chunkRepository,
                                 MaterialRepository materialRepository,
                                 HybridRanker ranker) {
        this.chunkRepository = chunkRepository;
        this.materialRepository = materialRepository;
        this.ranker = ranker;
    }

    @Override
    public List<RetrievedPassage> retrieve(Long courseId, String question) {
        return retrieveDetailed(courseId, question).stream().map(Hit::passage).toList();
    }

    public List<Hit> retrieveDetailed(Long courseId, String question) {
        if (courseId == null || question == null || question.isBlank()) {
            return List.of();
        }
        List<MaterialChunk> chunks = chunkRepository.findByCourseId(courseId);
        if (chunks.isEmpty()) {
            return List.of();
        }

        List<HybridRanker.Candidate> candidates = new ArrayList<>(chunks.size());
        for (MaterialChunk c : chunks) {
            // A vector from an older embedding version is ignored and computed again.
            float[] stored = Integer.valueOf(HashingEmbedder.VERSION).equals(c.getEmbeddingVersion())
                    ? VectorCodec.decode(c.getEmbedding()) : null;
            candidates.add(new HybridRanker.Candidate(c.getText(), stored));
        }

        List<HybridRanker.Ranked> ranked = ranker.rank(question, candidates);
        if (ranked.isEmpty()) {
            return List.of();
        }

        Map<Long, String> titles = materialRepository.findAllById(
                        ranked.stream().map(r -> chunks.get(r.index()).getMaterialId()).distinct().toList())
                .stream().collect(Collectors.toMap(Material::getId, Material::getTitle));

        List<Hit> hits = new ArrayList<>(ranked.size());
        for (HybridRanker.Ranked r : ranked) {
            MaterialChunk c = chunks.get(r.index());
            RetrievedPassage passage = new RetrievedPassage(
                    c.getMaterialId(),
                    titles.getOrDefault(c.getMaterialId(), "Material"),
                    c.getPage(),
                    c.getText());
            hits.add(new Hit(passage, r.bm25(), r.cosine(), r.score()));
        }
        return hits;
    }
}
