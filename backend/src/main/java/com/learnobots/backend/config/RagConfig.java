package com.learnobots.backend.config;

import com.learnobots.backend.rag.HashingEmbedder;
import com.learnobots.backend.rag.HybridRanker;
import com.learnobots.backend.rag.RagSettings;
import com.learnobots.backend.rag.TextChunker;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Creates the retrieval building blocks once, with the settings from application.properties. */
@Configuration
public class RagConfig {

    @Bean
    public TextChunker textChunker(RagSettings settings) {
        return new TextChunker(settings.chunkSize(), settings.chunkOverlap());
    }

    @Bean
    public HashingEmbedder hashingEmbedder(RagSettings settings) {
        return new HashingEmbedder(settings.dimensions());
    }

    @Bean
    public HybridRanker hybridRanker(HashingEmbedder embedder, RagSettings settings) {
        return new HybridRanker(embedder, settings.rankerConfig());
    }
}
