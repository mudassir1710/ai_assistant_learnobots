package com.learnobots.backend.rag;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** The retrieval settings from application.properties (prefix "rag."). */
@Component
public class RagSettings {

    private final int chunkSize;
    private final int chunkOverlap;
    private final int dimensions;
    private final HybridRanker.Config rankerConfig;

    public RagSettings(@Value("${rag.chunk.size:900}") int chunkSize,
                       @Value("${rag.chunk.overlap:150}") int chunkOverlap,
                       @Value("${rag.embedding.dimensions:512}") int dimensions,
                       @Value("${rag.top-k:4}") int topK,
                       @Value("${rag.candidate-pool:20}") int candidatePool,
                       @Value("${rag.min-cosine:0.30}") double minCosine,
                       @Value("${rag.min-bm25:0.0}") double minBm25,
                       @Value("${rag.rrf-k:60}") int rrfK,
                       @Value("${rag.mmr-lambda:0.7}") double mmrLambda) {
        this.chunkSize = chunkSize;
        this.chunkOverlap = chunkOverlap;
        this.dimensions = dimensions;
        this.rankerConfig = new HybridRanker.Config(topK, candidatePool, minCosine, rrfK, mmrLambda, minBm25);
    }

    public int chunkSize() { return chunkSize; }
    public int chunkOverlap() { return chunkOverlap; }
    public int dimensions() { return dimensions; }
    public HybridRanker.Config rankerConfig() { return rankerConfig; }
}
