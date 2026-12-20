package com.learnobots.backend.rag;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextChunkerTest {

    private static String sentences(int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= count; i++) {
            sb.append("Sentence number ").append(i).append(" is here. ");
        }
        return sb.toString();
    }

    @Test
    void shortTextIsOneChunk() {
        TextChunker chunker = new TextChunker(200, 50);
        assertEquals(List.of("A short text."), chunker.split("  A   short\n text. "));
    }

    @Test
    void emptyInputGivesNoChunks() {
        TextChunker chunker = new TextChunker(200, 50);
        assertEquals(List.of(), chunker.split(null));
        assertEquals(List.of(), chunker.split("   \n "));
    }

    @Test
    void chunksNeverExceedTheLimit() {
        TextChunker chunker = new TextChunker(200, 60);
        List<String> chunks = chunker.split(sentences(40));
        assertTrue(chunks.size() > 1);
        for (String c : chunks) {
            assertTrue(c.length() <= 200, "chunk too long: " + c.length());
        }
    }

    @Test
    void everySentenceIsKept() {
        TextChunker chunker = new TextChunker(200, 60);
        String joined = String.join(" | ", chunker.split(sentences(40)));
        for (int i = 1; i <= 40; i++) {
            assertTrue(joined.contains("Sentence number " + i + " is here."), "missing sentence " + i);
        }
    }

    @Test
    void neighbouringChunksOverlap() {
        TextChunker chunker = new TextChunker(200, 60);
        List<String> chunks = chunker.split(sentences(40));
        for (int i = 0; i + 1 < chunks.size(); i++) {
            String prev = chunks.get(i);
            String lastSentence = prev.substring(prev.lastIndexOf("Sentence"));
            assertTrue(chunks.get(i + 1).contains(lastSentence),
                    "chunk " + (i + 1) + " does not repeat the end of chunk " + i);
        }
    }

    @Test
    void textWithoutPunctuationIsCutAtWordBoundaries() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            sb.append("word").append(i).append(' ');
        }
        TextChunker chunker = new TextChunker(200, 0);
        List<String> chunks = chunker.split(sb.toString());
        List<String> words = new ArrayList<>();
        for (String c : chunks) {
            assertTrue(c.length() <= 200);
            words.addAll(List.of(c.split(" ")));
        }
        assertEquals(300, words.size());
        assertEquals("word299", words.get(299));
    }

    @Test
    void longUnbrokenInputKeepsUnicodePairsTogether() {
        String text = "a".repeat(99) + "\uD83D\uDE00" + "x".repeat(100_000);
        var chunks = new TextChunker(100, 0).split(text);
        assertEquals(text, String.join("", chunks));
        assertTrue(chunks.stream().noneMatch(s -> Character.isHighSurrogate(s.charAt(s.length() - 1))));
    }

    @Test
    void badSettingsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new TextChunker(50, 0));
        assertThrows(IllegalArgumentException.class, () -> new TextChunker(200, -1));
        assertThrows(IllegalArgumentException.class, () -> new TextChunker(200, 150));
    }
}
