package com.learnobots.backend.rag;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RankFusionTest {

    @Test
    void rankAboveOrdersBestFirstAndDropsLowScores() {
        List<Integer> r = RankFusion.rankAbove(new double[]{0.1, 0.9, 0.0, 0.5, 0.5}, 0.05);
        assertEquals(List.of(1, 3, 4, 0), r);
    }

    @Test
    void rankAboveIsEmptyWhenNothingPassesTheFloor() {
        assertEquals(List.of(), RankFusion.rankAbove(new double[]{0.0, 0.0}, 0.0));
    }

    @Test
    void itemHighInBothListsWins() {
        Map<Integer, Double> fused = RankFusion.reciprocalRankFusion(
                List.of(List.of(2, 0, 1), List.of(2, 1)), 60);
        assertEquals(List.of(2, 1, 0), new ArrayList<>(fused.keySet()));
    }

    @Test
    void scoreIsOneOverKPlusRank() {
        Map<Integer, Double> fused = RankFusion.reciprocalRankFusion(
                List.of(List.of(7), List.of(7)), 60);
        assertEquals(2.0 / 61.0, fused.get(7), 1e-12);
    }

    @Test
    void itemInOnlyOneListIsStillIncluded() {
        Map<Integer, Double> fused = RankFusion.reciprocalRankFusion(
                List.of(List.of(0), List.of(1)), 60);
        assertEquals(2, fused.size());
        assertEquals(List.of(0, 1), new ArrayList<>(fused.keySet()));
    }
}
