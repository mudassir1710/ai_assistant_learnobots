package com.learnobots.backend.service;

import com.learnobots.backend.entity.MaterialChunk;
import com.learnobots.backend.rag.HashingEmbedder;
import com.learnobots.backend.rag.VectorCodec;
import com.learnobots.backend.repository.MaterialChunkRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * At start-up, gives a vector to every chunk that has none (material uploaded before vector
 * search existed) or whose vector came from an older embedding version.
 */
@Component
public class EmbeddingBackfill implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingBackfill.class);
    private static final int BATCH = 200;

    private final MaterialChunkRepository chunkRepository;
    private final HashingEmbedder embedder;

    public EmbeddingBackfill(MaterialChunkRepository chunkRepository, HashingEmbedder embedder) {
        this.chunkRepository = chunkRepository;
        this.embedder = embedder;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            List<MaterialChunk> stale = chunkRepository
                    .findByEmbeddingVersionIsNullOrEmbeddingVersionNot(HashingEmbedder.VERSION);
            if (stale.isEmpty()) {
                return;
            }
            for (int from = 0; from < stale.size(); from += BATCH) {
                List<MaterialChunk> batch = stale.subList(from, Math.min(stale.size(), from + BATCH));
                for (MaterialChunk c : batch) {
                    c.setEmbedding(VectorCodec.encode(embedder.embed(c.getText())));
                    c.setEmbeddingVersion(HashingEmbedder.VERSION);
                }
                chunkRepository.saveAll(batch);
            }
            log.info("Embedded {} existing chunks.", stale.size());
        } catch (RuntimeException e) {
            // Search still works without stored vectors; they are then computed per question.
            log.warn("Embedding backfill skipped ({})", e.getClass().getSimpleName());
        }
    }
}
