package com.learnobots.backend.rag;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextAnalyzerTest {

    @Test
    void wordFormsShareOneToken() {
        assertEquals(List.of("loop"), TextAnalyzer.tokens("loops"));
        assertEquals(List.of("loop"), TextAnalyzer.tokens("looping"));
        assertEquals(List.of("loop"), TextAnalyzer.tokens("looped"));
        assertEquals(List.of("class"), TextAnalyzer.tokens("classes"));
        assertEquals(List.of("library"), TextAnalyzer.tokens("libraries"));
        assertEquals(TextAnalyzer.tokens("coding"), TextAnalyzer.tokens("code"));
    }

    @Test
    void stringIsNotCutDownToStr() {
        assertEquals(List.of("string"), TextAnalyzer.tokens("string"));
        assertEquals(List.of("string"), TextAnalyzer.tokens("strings"));
    }

    @Test
    void synonymsMapToOneToken() {
        assertEquals(TextAnalyzer.tokens("function"), TextAnalyzer.tokens("method"));
        assertEquals(TextAnalyzer.tokens("loop"), TextAnalyzer.tokens("iteration"));
        assertEquals(TextAnalyzer.tokens("error"), TextAnalyzer.tokens("exceptions"));
        assertEquals(TextAnalyzer.tokens("parameter"), TextAnalyzer.tokens("args"));
    }

    @Test
    void stopWordsAndShortWordsAreDropped() {
        assertEquals(List.of("loop"), TextAnalyzer.tokens("What is the loop?"));
    }

    @Test
    void nullAndBlankGiveNoTokens() {
        assertEquals(List.of(), TextAnalyzer.tokens(null));
        assertEquals(List.of(), TextAnalyzer.tokens("   "));
        assertEquals(List.of(), TextAnalyzer.tokens("?!"));
    }
}
