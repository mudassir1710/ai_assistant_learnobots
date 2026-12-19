package com.learnobots.backend.rag;

/** Small helpers for dense float vectors. */
public final class VectorMath {

    private VectorMath() {
    }

    public static float dot(float[] a, float[] b) {
        if (a.length != b.length) {
            throw new IllegalArgumentException("Vectors must have the same length.");
        }
        float sum = 0f;
        for (int i = 0; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }

    public static float norm(float[] v) {
        return (float) Math.sqrt(dot(v, v));
    }

    /** Scales the vector to length 1 in place. A zero vector is left unchanged. */
    public static void normalize(float[] v) {
        float n = norm(v);
        if (n == 0f) {
            return;
        }
        for (int i = 0; i < v.length; i++) {
            v[i] /= n;
        }
    }

    /** Cosine similarity in [-1, 1]; 0 if either vector is all zeros. */
    public static float cosine(float[] a, float[] b) {
        float na = norm(a);
        float nb = norm(b);
        if (na == 0f || nb == 0f) {
            return 0f;
        }
        return dot(a, b) / (na * nb);
    }
}
