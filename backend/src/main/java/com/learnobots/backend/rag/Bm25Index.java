package com.learnobots.backend.rag;

import java.util.*;

/**
 * BM25 keyword ranking over a small set of documents (the chunks of one course).
 * Rare words count for more than common ones, and long chunks are not favoured.
 */
public final class Bm25Index {

    private static final double K1 = 1.5;
    private static final double B = 0.75;

    private final List<Map<String, Integer>> termCounts = new ArrayList<>();
    private final double[] lengths;
    private final double averageLength;
    private final Map<String, Integer> documentFrequency = new HashMap<>();

    public Bm25Index(List<List<String>> documents) {
        lengths = new double[documents.size()];
        double total = 0;
        for (int i = 0; i < documents.size(); i++) {
            Map<String, Integer> counts = new HashMap<>();
            for (String token : documents.get(i)) {
                counts.merge(token, 1, Integer::sum);
            }
            termCounts.add(counts);
            lengths[i] = documents.get(i).size();
            total += lengths[i];
            for (String term : counts.keySet()) {
                documentFrequency.merge(term, 1, Integer::sum);
            }
        }
        averageLength = documents.isEmpty() ? 0 : total / documents.size();
    }

    /** One score per document, in the order the documents were given. 0 means no shared word. */
    public double[] scores(List<String> queryTokens) {
        double[] result = new double[termCounts.size()];
        int n = termCounts.size();
        for (String term : new LinkedHashSet<>(queryTokens)) {
            Integer df = documentFrequency.get(term);
            if (df == null) {
                continue;
            }
            double idf = Math.log(1.0 + (n - df + 0.5) / (df + 0.5));
            for (int i = 0; i < n; i++) {
                Integer tf = termCounts.get(i).get(term);
                if (tf == null) {
                    continue;
                }
                double norm = 1.0 - B + B * (lengths[i] / (averageLength == 0 ? 1 : averageLength));
                result[i] += idf * (tf * (K1 + 1.0)) / (tf + K1 * norm);
            }
        }
        return result;
    }
}
