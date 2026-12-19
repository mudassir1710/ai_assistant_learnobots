package com.learnobots.backend.rag;

import java.util.*;

/** Combines several ranked lists into one (Reciprocal Rank Fusion). */
public final class RankFusion {

    private RankFusion() {
    }

    /** Indexes whose score is strictly above the floor, best first (ties: lower index first). */
    public static List<Integer> rankAbove(double[] scores, double floor) {
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < scores.length; i++) {
            if (scores[i] > floor) {
                ids.add(i);
            }
        }
        ids.sort((a, b) -> {
            int c = Double.compare(scores[b], scores[a]);
            return c != 0 ? c : Integer.compare(a, b);
        });
        return ids;
    }

    /**
     * Each list gives an item 1 / (k + rank). Items that are high in several lists win.
     * The result is ordered best first.
     */
    public static Map<Integer, Double> reciprocalRankFusion(List<List<Integer>> rankings, int k) {
        Map<Integer, Double> fused = new HashMap<>();
        for (List<Integer> ranking : rankings) {
            for (int pos = 0; pos < ranking.size(); pos++) {
                fused.merge(ranking.get(pos), 1.0 / (k + pos + 1), Double::sum);
            }
        }
        List<Map.Entry<Integer, Double>> entries = new ArrayList<>(fused.entrySet());
        entries.sort((a, b) -> {
            int c = Double.compare(b.getValue(), a.getValue());
            return c != 0 ? c : Integer.compare(a.getKey(), b.getKey());
        });
        Map<Integer, Double> sorted = new LinkedHashMap<>();
        for (Map.Entry<Integer, Double> e : entries) {
            sorted.put(e.getKey(), e.getValue());
        }
        return sorted;
    }
}
