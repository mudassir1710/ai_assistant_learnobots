package com.learnobots.backend.rag;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MmrSelectorTest {

    private final float[][] vectors = {
            {1f, 0f},      // 0
            {1f, 0f},      // 1: an exact copy of 0
            {0f, 1f}       // 2: different content
    };
    private final double[] relevance = {1.0, 0.95, 0.6};

    @Test
    void skipsTheNearCopyWhenDiversityMatters() {
        List<Integer> picked = MmrSelector.select(List.of(0, 1, 2), relevance, vectors, 0.5, 2);
        assertEquals(List.of(0, 2), picked);
    }

    @Test
    void pureRelevanceKeepsTheCopy() {
        List<Integer> picked = MmrSelector.select(List.of(0, 1, 2), relevance, vectors, 1.0, 2);
        assertEquals(List.of(0, 1), picked);
    }

    @Test
    void returnsEverythingWhenKIsLarge() {
        List<Integer> picked = MmrSelector.select(List.of(0, 1, 2), relevance, vectors, 0.7, 10);
        assertEquals(3, picked.size());
    }

    @Test
    void missingVectorsAreTreatedAsDifferent() {
        float[][] none = {null, null, null};
        List<Integer> picked = MmrSelector.select(List.of(0, 1, 2), relevance, none, 0.5, 2);
        assertEquals(List.of(0, 1), picked);
    }
}
