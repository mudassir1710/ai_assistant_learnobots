package com.learnobots.backend.rag;

import java.util.List;

/**
 * Turns text into a fixed-size vector using the "hashing trick".
 *
 * Every word, every pair of neighbouring words and every 3-letter piece of a word is hashed
 * into one of N slots (with a +/- sign to cancel collisions). Two texts that share words,
 * word forms or phrases get vectors that point in a similar direction, which is what the
 * cosine similarity measures. It runs fully offline, needs no API key and no model download.
 *
 * It is a lexical embedding: it handles word forms, phrases and the small synonym groups in
 * TextAnalyzer, but it does not know that unrelated words mean the same thing.
 */
public final class HashingEmbedder {

    /** Bump this when the embedding changes, so old stored vectors are recomputed. */
    public static final int VERSION = 1;

    private static final float WORD_WEIGHT = 1.0f;
    private static final float PAIR_WEIGHT = 0.6f;
    private static final float PIECE_WEIGHT = 0.25f;

    private final int dimensions;

    public HashingEmbedder(int dimensions) {
        if (dimensions < 64) {
            throw new IllegalArgumentException("dimensions must be at least 64.");
        }
        this.dimensions = dimensions;
    }

    public int dimensions() {
        return dimensions;
    }

    /** Returns a unit-length vector, or an all-zero vector if the text has no usable words. */
    public float[] embed(String text) {
        float[] v = new float[dimensions];
        List<String> tokens = TextAnalyzer.tokens(text);
        for (int i = 0; i < tokens.size(); i++) {
            String t = tokens.get(i);
            add(v, "w:" + t, WORD_WEIGHT);
            if (i + 1 < tokens.size()) {
                add(v, "p:" + t + " " + tokens.get(i + 1), PAIR_WEIGHT);
            }
            if (t.length() >= 4) {
                String padded = "#" + t + "#";
                for (int j = 0; j + 3 <= padded.length(); j++) {
                    add(v, "c:" + padded.substring(j, j + 3), PIECE_WEIGHT);
                }
            }
        }
        VectorMath.normalize(v);
        return v;
    }

    private void add(float[] v, String feature, float weight) {
        int h = hash(feature);
        int slot = Math.floorMod(h, dimensions);
        float sign = (h & (1 << 30)) == 0 ? 1f : -1f;
        v[slot] += sign * weight;
    }

    // FNV-1a with a final bit mix.
    private static int hash(String s) {
        int h = 0x811c9dc5;
        for (int i = 0; i < s.length(); i++) {
            h ^= s.charAt(i);
            h *= 0x01000193;
        }
        h ^= h >>> 16;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        return h;
    }
}
