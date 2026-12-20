package com.learnobots.backend.rag;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The retrieval pipeline, with no database or web code in it:
 * BM25 keyword ranking + vector similarity, merged with Reciprocal Rank Fusion,
 * then trimmed with MMR so the chosen passages are not repeats of each other.
 */
public final class HybridRanker {

    /** topK passages are returned, chosen from the best poolSize ones. */
    public record Config(int topK, int poolSize, double minCosine, int rrfK, double mmrLambda, double minBm25) {
        public Config(int topK, int poolSize, double minCosine, int rrfK, double mmrLambda) {
            this(topK, poolSize, minCosine, rrfK, mmrLambda, 0.0);
        }

        public Config {
            if (!(minBm25 >= 0) || !Double.isFinite(minBm25) || !(minCosine >= 0 && minCosine <= 1)) {
                throw new IllegalArgumentException("Expected a nonnegative BM25 floor and cosine floor from 0 to 1.");
            }
        }

        public static Config defaults() {
            return new Config(4, 20, 0.30, 60, 0.7);
        }
    }

    /** A chunk of text and, if already stored, its vector. A null vector is computed on the fly. */
    public record Candidate(String text, float[] vector) {
    }

    /** index points into the candidate list that was passed in. */
    public record Ranked(int index, double bm25, double cosine, double score) {
    }

    private final HashingEmbedder embedder;
    private final Config config;

    public HybridRanker(HashingEmbedder embedder, Config config) {
        this.embedder = embedder;
        this.config = config;
    }

    public List<Ranked> rank(String question, List<Candidate> candidates) {
        List<String> queryTokens = TextAnalyzer.tokens(question);
        if (queryTokens.isEmpty() || candidates.isEmpty()) {
            return List.of();
        }
        int n = candidates.size();

        List<List<String>> documents = new ArrayList<>(n);
        for (Candidate c : candidates) {
            documents.add(TextAnalyzer.tokens(c.text()));
        }
        double[] bm25 = new Bm25Index(documents).scores(queryTokens);

        float[] queryVector = embedder.embed(question);
        float[][] vectors = new float[n][];
        double[] cosine = new double[n];
        for (int i = 0; i < n; i++) {
            float[] v = candidates.get(i).vector();
            vectors[i] = (v != null && v.length == embedder.dimensions())
                    ? v : embedder.embed(candidates.get(i).text());
            cosine[i] = VectorMath.cosine(queryVector, vectors[i]);
        }

        List<Integer> lexical = RankFusion.rankAbove(bm25, config.minBm25());
        List<Integer> semantic = RankFusion.rankAbove(cosine, config.minCosine());
        if (lexical.isEmpty() && semantic.isEmpty()) {
            return List.of();
        }

        Map<Integer, Double> fused = RankFusion.reciprocalRankFusion(
                List.of(lexical, semantic), config.rrfK());
        List<Integer> pool = fused.keySet().stream().limit(config.poolSize()).toList();

        double best = fused.get(pool.get(0));
        double[] relevance = new double[n];
        for (int idx : pool) {
            relevance[idx] = fused.get(idx) / best;
        }

        List<Integer> picked = MmrSelector.select(pool, relevance, vectors,
                config.mmrLambda(), config.topK());
        List<Ranked> result = new ArrayList<>();
        for (int idx : picked) {
            result.add(new Ranked(idx, bm25[idx], cosine[idx], fused.get(idx)));
        }
        return result;
    }
}
