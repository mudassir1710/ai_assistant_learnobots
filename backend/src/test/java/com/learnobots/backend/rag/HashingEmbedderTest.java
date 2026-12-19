package com.learnobots.backend.rag;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HashingEmbedderTest {

    private final HashingEmbedder embedder = new HashingEmbedder(512);

    private double similarity(String a, String b) {
        return VectorMath.cosine(embedder.embed(a), embedder.embed(b));
    }

    @Test
    void vectorHasTheRequestedSizeAndUnitLength() {
        float[] v = embedder.embed("A variable stores a value in memory.");
        assertEquals(512, v.length);
        assertEquals(1.0, VectorMath.norm(v), 1e-5);
    }

    @Test
    void sameTextGivesSameVector() {
        assertArrayEquals(embedder.embed("for loops in Python"), embedder.embed("for loops in Python"));
    }

    @Test
    void textWithoutUsableWordsGivesZeroVector() {
        assertEquals(0.0, VectorMath.norm(embedder.embed("the of and ?!")), 0.0);
        assertEquals(0.0, VectorMath.norm(embedder.embed(null)), 0.0);
    }

    @Test
    void wordFormsAndSynonymsAreTreatedAsTheSame() {
        assertEquals(1.0, similarity("loops", "looping"), 1e-5);
        assertEquals(1.0, similarity("define a method", "define a function"), 1e-5);
    }

    @Test
    void relatedTextIsCloserThanUnrelatedText() {
        String doc = "A variable is a named place in memory that stores a value. "
                + "In Python you create a variable by assigning a value.";
        double related = similarity("what is a variable", doc);
        double unrelated = similarity("who won the football world cup", doc);
        assertTrue(related > 0.30, "related was " + related);
        assertTrue(unrelated < 0.30, "unrelated was " + unrelated);
        assertTrue(related > unrelated);
    }

    @Test
    void tooSmallSizeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new HashingEmbedder(16));
    }
}
