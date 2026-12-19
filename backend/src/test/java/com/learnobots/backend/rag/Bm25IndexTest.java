package com.learnobots.backend.rag;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class Bm25IndexTest {

    @Test
    void documentWithoutAnyQueryWordScoresZero() {
        Bm25Index index = new Bm25Index(List.of(
                List.of("loop", "python"),
                List.of("variable", "python")));
        double[] s = index.scores(List.of("loop"));
        assertTrue(s[0] > 0);
        assertEquals(0.0, s[1], 0.0);
    }

    @Test
    void rareWordsCountForMoreThanCommonWords() {
        Bm25Index index = new Bm25Index(List.of(
                List.of("python", "recursion"),
                List.of("python", "variable"),
                List.of("python", "loop"),
                List.of("python", "class")));
        double[] s = index.scores(List.of("python", "recursion"));
        assertTrue(s[0] > s[1]);
        assertEquals(s[1], s[2], 1e-12);
    }

    @Test
    void shorterDocumentWinsWhenTheWordCountIsEqual() {
        Bm25Index index = new Bm25Index(List.of(
                List.of("loop", "a1", "a2", "a3", "a4", "a5", "a6", "a7", "a8"),
                List.of("loop", "b1")));
        double[] s = index.scores(List.of("loop"));
        assertTrue(s[1] > s[0]);
    }

    @Test
    void repeatingAWordHelpsButWithDiminishingReturns() {
        Bm25Index index = new Bm25Index(List.of(
                List.of("loop", "x", "y"),
                List.of("loop", "loop", "y"),
                List.of("loop", "loop", "loop")));
        double[] s = index.scores(List.of("loop"));
        assertTrue(s[1] > s[0]);
        assertTrue(s[2] > s[1]);
        assertTrue(s[2] - s[1] < s[1] - s[0]);
    }

    @Test
    void emptyIndexAndUnknownWordsAreSafe() {
        assertEquals(0, new Bm25Index(List.of()).scores(List.of("loop")).length);
        double[] s = new Bm25Index(List.of(List.of("loop"))).scores(List.of("nothing"));
        assertEquals(0.0, s[0], 0.0);
    }
}
