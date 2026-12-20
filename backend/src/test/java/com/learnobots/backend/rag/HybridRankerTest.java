package com.learnobots.backend.rag;

import com.learnobots.backend.rag.HybridRanker.Candidate;
import com.learnobots.backend.rag.HybridRanker.Config;
import com.learnobots.backend.rag.HybridRanker.Ranked;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HybridRankerTest {

    private static final String VARIABLES =
            "A variable is a named place in memory that stores a value. "
                    + "In Python you create a variable by assigning a value with the equals sign.";
    private static final String LOOPS =
            "A for loop repeats a block of code once for each item in a sequence. "
                    + "A while loop repeats as long as its condition is true.";
    private static final String FUNCTIONS =
            "A function is a reusable block of code defined with the def keyword. "
                    + "Functions take parameters and can return a value.";

    private final HashingEmbedder embedder = new HashingEmbedder(512);
    private final HybridRanker ranker = new HybridRanker(embedder, Config.defaults());

    private static List<Candidate> course() {
        return List.of(new Candidate(VARIABLES, null),
                new Candidate(LOOPS, null),
                new Candidate(FUNCTIONS, null));
    }

    @Test
    void bestMatchComesFirst() {
        List<Ranked> r = ranker.rank("what is a variable", course());
        assertFalse(r.isEmpty());
        assertEquals(0, r.get(0).index());
    }

    @Test
    void synonymFindsTheRightChunk() {
        List<Ranked> r = ranker.rank("define a method", course());
        assertFalse(r.isEmpty());
        assertEquals(2, r.get(0).index());
    }

    @Test
    void wordFormFindsTheRightChunk() {
        List<Ranked> r = ranker.rank("explain looping", course());
        assertEquals(1, r.get(0).index());
    }

    @Test
    void offTopicQuestionGivesNothing() {
        assertTrue(ranker.rank("who won the football world cup", course()).isEmpty());
        assertTrue(ranker.rank("what is photosynthesis", course()).isEmpty());
    }

    @Test
    void emptyInputsGiveNothing() {
        assertTrue(ranker.rank("what is a variable", List.of()).isEmpty());
        assertTrue(ranker.rank("the of and", course()).isEmpty());
        assertTrue(ranker.rank(null, course()).isEmpty());
    }

    @Test
    void storedVectorsAreUsedWhenGiven() {
        // A chunk whose text has nothing to do with the question, but whose stored vector
        // is the question's own vector, is still found through the vector side.
        float[] stored = embedder.embed("recursion base case");
        List<Candidate> candidates = List.of(
                new Candidate("Nothing about it here.", stored),
                new Candidate(LOOPS, null));
        List<Ranked> r = ranker.rank("recursion base case", candidates);
        assertEquals(0, r.get(0).index());
        assertEquals(0.0, r.get(0).bm25(), 0.0);
        assertEquals(1.0, r.get(0).cosine(), 1e-5);
    }

    @Test
    void wrongSizedStoredVectorIsRecomputed() {
        List<Candidate> candidates = List.of(new Candidate(VARIABLES, new float[]{1f, 2f}));
        List<Ranked> r = ranker.rank("what is a variable", candidates);
        assertEquals(1, r.size());
        assertTrue(r.get(0).cosine() > 0.30);
    }

    @Test
    void configurableFloorsAreAppliedIndependentlyBeforeFusion() {
        var candidates = List.of(new Candidate("loops", new float[512]));
        assertEquals(1, ranker.rank("loops", candidates).size());
        var strict = new HybridRanker(embedder, new Config(4, 20, 0.30, 60, 0.7, 1.0));
        assertTrue(strict.rank("loops", candidates).isEmpty());
        var semantic = List.of(new Candidate("unrelated", embedder.embed("loops")));
        assertEquals(1, strict.rank("loops", semantic).size());
        assertThrows(IllegalArgumentException.class, () -> new Config(4, 20, -0.1, 60, 0.7));
        assertThrows(IllegalArgumentException.class, () -> new Config(4, 20, 0.3, 60, 0.7, -0.1));
    }

    @Test
    void neverReturnsMoreThanTopK() {
        HybridRanker small = new HybridRanker(embedder, new Config(2, 20, 0.30, 60, 0.7));
        List<Candidate> many = List.of(
                new Candidate("loop one: a loop repeats code", null),
                new Candidate("loop two: a loop repeats code again", null),
                new Candidate("loop three: use a loop to repeat", null),
                new Candidate("loop four: every loop needs a condition", null));
        assertEquals(2, small.rank("how does a loop work", many).size());
    }

    @Test
    void repeatedPassagesAreSkippedInFavourOfDifferentOnes() {
        HybridRanker diverse = new HybridRanker(embedder, new Config(2, 20, 0.30, 60, 0.4));
        String copy = "A loop repeats a block of code many times.";
        List<Candidate> candidates = List.of(
                new Candidate(copy, null),
                new Candidate(copy, null),
                new Candidate("The break statement stops a loop early.", null));
        List<Ranked> r = diverse.rank("how does a loop work", candidates);
        assertEquals(2, r.size());
        assertTrue(r.stream().anyMatch(x -> x.index() == 2));
    }
}
