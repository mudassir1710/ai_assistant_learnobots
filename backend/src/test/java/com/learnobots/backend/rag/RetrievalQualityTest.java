package com.learnobots.backend.rag;

import com.learnobots.backend.rag.HybridRanker.Candidate;
import com.learnobots.backend.rag.HybridRanker.Config;
import com.learnobots.backend.rag.HybridRanker.Ranked;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Measures retrieval on a small sample course: how often the right passage is in the top 3,
 * for the hybrid retriever and for the plain word-overlap method it replaces.
 */
class RetrievalQualityTest {

    private static final String[] CHUNKS = {
            /* 0 */ "A variable is a named place in memory that stores a value. In Python you create a "
            + "variable by assigning a value with the equals sign, for example age = 20.",
            /* 1 */ "A for loop repeats a block of code once for each item in a sequence. A while loop keeps "
            + "repeating as long as its condition is true. Use break to leave a loop early.",
            /* 2 */ "A function is a reusable block of code defined with the def keyword. Functions take "
            + "parameters, run their body and can return a value with the return statement.",
            /* 3 */ "A list stores many values in order inside square brackets. You can add items with append "
            + "and read an item by its index starting at zero.",
            /* 4 */ "An if statement runs code only when a condition is true. Use elif for extra conditions "
            + "and else for the fallback case.",
            /* 5 */ "Exceptions are errors that happen while a program runs. Use try and except blocks to catch "
            + "an exception so the program does not crash.",
            /* 6 */ "A class is a blueprint for objects. It groups data attributes and methods together. "
            + "Inheritance lets a child class reuse the code of a parent class.",
            /* 7 */ "A dictionary stores key and value pairs. You read a value by its key, and you can "
            + "add or change a pair with square brackets.",
    };

    // question -> index of the chunk that answers it
    private static final Object[][] QUESTIONS = {
            {"what is a variable", 0},
            {"how do I store a value in memory", 0},
            {"explain loops", 1},
            {"what does looping over items mean", 1},
            {"how to repeat code until a condition is false", 1},
            {"how do I define a function", 2},
            {"what is a method and how do I return a value", 2},
            {"how do I add an item to a list", 3},
            {"what is the index of the first element", 3},
            {"how does an if else statement work", 4},
            {"how to handle errors without crashing", 5},
            {"how do I catch exceptions", 5},
            {"what is inheritance", 6},
            {"explain classes and objects", 6},
            {"how do I read a value by its key", 7},
    };

    private static final String[] OFF_TOPIC = {
            "who won the football world cup",
            "what is the capital of France",
            "what is photosynthesis",
            "how do I bake a chocolate cake",
    };

    private final HybridRanker ranker =
            new HybridRanker(new HashingEmbedder(512), Config.defaults());

    private static List<Candidate> candidates() {
        List<Candidate> list = new ArrayList<>();
        for (String c : CHUNKS) {
            list.add(new Candidate(c, null));
        }
        return list;
    }

    @Test
    void hybridFindsTheRightPassageInTheTopThree() {
        int hits = 0;
        List<String> misses = new ArrayList<>();
        for (Object[] q : QUESTIONS) {
            List<Ranked> r = ranker.rank((String) q[0], candidates());
            boolean hit = r.stream().limit(3).anyMatch(x -> x.index() == (int) q[1]);
            if (hit) {
                hits++;
            } else {
                misses.add((String) q[0]);
            }
        }
        double rate = hits / (double) QUESTIONS.length;
        assertTrue(rate >= 0.9, "hit rate " + rate + ", missed: " + misses);
    }

    @Test
    void hybridIsAtLeastAsGoodAsTheOldKeywordMethod() {
        int hybrid = 0;
        int baseline = 0;
        for (Object[] q : QUESTIONS) {
            int expected = (int) q[1];
            if (ranker.rank((String) q[0], candidates()).stream().limit(3).anyMatch(x -> x.index() == expected)) {
                hybrid++;
            }
            if (oldKeywordTop3((String) q[0]).contains(expected)) {
                baseline++;
            }
        }
        assertTrue(hybrid >= baseline, "hybrid " + hybrid + " vs keyword " + baseline);
    }

    @Test
    void offTopicQuestionsFindNothing() {
        for (String q : OFF_TOPIC) {
            List<Ranked> r = ranker.rank(q, candidates());
            assertTrue(r.isEmpty(), "found passages for: " + q);
        }
    }

    // ---- the previous method (raw word overlap), kept here only as a yardstick ----

    private static final Set<String> OLD_STOP_WORDS = Set.of(
            "the", "and", "for", "are", "but", "not", "you", "what", "how", "why", "when",
            "where", "which", "who", "does", "did", "can", "could", "would", "should",
            "this", "that", "with", "from", "about", "into", "your", "have", "has", "had",
            "was", "were", "give", "tell", "show", "explain", "please", "example",
            "short", "one", "mean", "means");

    private static List<Integer> oldKeywordTop3(String question) {
        List<String> words = new ArrayList<>();
        for (String w : question.toLowerCase().split("[^a-z0-9_]+")) {
            if (w.length() >= 3 && !OLD_STOP_WORDS.contains(w) && !words.contains(w)) {
                words.add(w);
            }
        }
        List<int[]> scored = new ArrayList<>();
        for (int i = 0; i < CHUNKS.length; i++) {
            String text = CHUNKS[i].toLowerCase();
            int score = 0;
            for (String w : words) {
                int n = 0;
                for (int from = 0; (from = text.indexOf(w, from)) >= 0; from += w.length()) {
                    n++;
                }
                score += Math.min(n, 5);
            }
            if (score > 0) {
                scored.add(new int[]{i, score});
            }
        }
        scored.sort((a, b) -> Integer.compare(b[1], a[1]));
        List<Integer> top = new ArrayList<>();
        for (int k = 0; k < Math.min(3, scored.size()); k++) {
            top.add(scored.get(k)[0]);
        }
        return top;
    }
}
