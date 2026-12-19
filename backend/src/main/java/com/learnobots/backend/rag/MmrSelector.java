package com.learnobots.backend.rag;

import java.util.ArrayList;
import java.util.List;

/**
 * Maximal Marginal Relevance: picks passages that are relevant to the question
 * but not near-copies of passages already picked.
 */
public final class MmrSelector {

    private MmrSelector() {
    }

    /**
     * @param candidates indexes to choose from
     * @param relevance  relevance per index, 0..1
     * @param vectors    unit vectors per index (null entries count as "not similar to anything")
     * @param lambda     1.0 = only relevance, 0.0 = only diversity
     * @param k          how many to pick
     */
    public static List<Integer> select(List<Integer> candidates, double[] relevance,
                                       float[][] vectors, double lambda, int k) {
        List<Integer> remaining = new ArrayList<>(candidates);
        List<Integer> picked = new ArrayList<>();
        while (!remaining.isEmpty() && picked.size() < k) {
            int best = -1;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (int idx : remaining) {
                double redundancy = 0;
                for (int p : picked) {
                    if (vectors[idx] != null && vectors[p] != null) {
                        redundancy = Math.max(redundancy, VectorMath.cosine(vectors[idx], vectors[p]));
                    }
                }
                double score = lambda * relevance[idx] - (1.0 - lambda) * redundancy;
                if (score > bestScore) {
                    bestScore = score;
                    best = idx;
                }
            }
            picked.add(best);
            remaining.remove(Integer.valueOf(best));
        }
        return picked;
    }
}
