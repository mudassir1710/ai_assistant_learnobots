package com.learnobots.backend.rag;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VectorMathTest {

    @Test
    void dotAndNorm() {
        assertEquals(11.0, VectorMath.dot(new float[]{1, 2}, new float[]{3, 4}), 1e-6);
        assertEquals(5.0, VectorMath.norm(new float[]{3, 4}), 1e-6);
    }

    @Test
    void normalizeGivesUnitLength() {
        float[] v = {3, 4};
        VectorMath.normalize(v);
        assertEquals(1.0, VectorMath.norm(v), 1e-6);
    }

    @Test
    void zeroVectorStaysZero() {
        float[] v = {0, 0, 0};
        VectorMath.normalize(v);
        assertEquals(0.0, VectorMath.norm(v), 0.0);
        assertEquals(0.0, VectorMath.cosine(v, new float[]{1, 0, 0}), 0.0);
    }

    @Test
    void cosineOfSameOppositeAndPerpendicular() {
        assertEquals(1.0, VectorMath.cosine(new float[]{1, 2}, new float[]{2, 4}), 1e-6);
        assertEquals(-1.0, VectorMath.cosine(new float[]{1, 0}, new float[]{-1, 0}), 1e-6);
        assertEquals(0.0, VectorMath.cosine(new float[]{1, 0}, new float[]{0, 1}), 1e-6);
    }

    @Test
    void differentLengthsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> VectorMath.dot(new float[]{1}, new float[]{1, 2}));
    }
}
