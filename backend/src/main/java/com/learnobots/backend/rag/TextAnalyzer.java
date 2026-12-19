package com.learnobots.backend.rag;

import java.util.*;

/**
 * Turns raw text into normalised search tokens.
 * The same analyzer is used for the course material and for the student's question,
 * so "loops", "looping" and "iteration" all end up as the same token.
 */
public final class TextAnalyzer {

    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            "the", "and", "for", "are", "but", "not", "you", "what", "how", "why", "when",
            "where", "which", "who", "whom", "does", "did", "can", "could", "would", "should",
            "this", "that", "these", "those", "with", "from", "about", "into", "your", "have",
            "has", "had", "was", "were", "been", "being", "will", "shall", "may", "might",
            "give", "tell", "show", "explain", "please", "example", "examples", "short", "one",
            "mean", "means", "its", "it", "is", "in", "on", "at", "to", "of", "or", "an", "as",
            "be", "by", "if", "so", "do", "we", "me", "my", "us", "he", "she", "they", "them",
            "their", "there", "then", "than", "also", "just", "some", "any", "all", "each",
            "more", "most", "such", "very", "too", "use", "used", "using", "get", "make",
            "need", "want", "know", "like", "between", "while", "during", "after", "before",
            "over", "under", "again", "here", "out", "off", "up", "down", "only", "own", "same",
            "other", "both", "few", "many", "much", "because", "until", "against", "through"));

    // Words that mean (almost) the same thing in an introductory programming course.
    // The first word of each group is the one all the others are mapped to.
    private static final Map<String, String> CANONICAL = new HashMap<>();

    static {
        group("function", "method", "procedure", "subroutine", "func", "fn");
        group("loop", "iteration", "iterate");
        group("variable", "var");
        group("error", "exception");
        group("condition", "conditional");
        group("parameter", "argument", "arg", "param");
        group("integer", "int");
        group("string", "str");
        group("boolean", "bool");
    }

    private TextAnalyzer() {
    }

    private static void group(String canonical, String... synonyms) {
        String target = stem(canonical);
        CANONICAL.put(target, target);
        for (String s : synonyms) {
            CANONICAL.put(stem(s), target);
        }
    }

    /** Splits the text into lower-case, stop-word-free, stemmed tokens. */
    public static List<String> tokens(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String raw : text.toLowerCase(Locale.ROOT).split("[^a-z0-9_]+")) {
            if (raw.length() < 2 || STOP_WORDS.contains(raw)) {
                continue;
            }
            out.add(normalize(raw));
        }
        return out;
    }

    static String normalize(String word) {
        String s = stem(word);
        return CANONICAL.getOrDefault(s, s);
    }

    /** A small suffix stripper: plurals, "-ed", "-ing" and a trailing "e". */
    static String stem(String word) {
        String w = word;
        int n = w.length();
        if (n <= 3) {
            return w;
        }

        if (w.endsWith("sses")) {
            w = w.substring(0, n - 2);
        } else if (w.endsWith("ies") && n > 4) {
            w = w.substring(0, n - 3) + "y";
        } else if (w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("us") && !w.endsWith("is")) {
            w = w.substring(0, n - 1);
        }

        n = w.length();
        if (w.endsWith("ing") && n > 5 && hasVowel(w.substring(0, n - 3))) {
            w = undouble(w.substring(0, n - 3));
        } else if (w.endsWith("ed") && n > 4 && hasVowel(w.substring(0, n - 2))) {
            w = undouble(w.substring(0, n - 2));
        }

        n = w.length();
        if (w.endsWith("e") && n > 3) {
            w = w.substring(0, n - 1);
        }
        return w;
    }

    private static boolean hasVowel(String s) {
        for (int i = 0; i < s.length(); i++) {
            if ("aeiouy".indexOf(s.charAt(i)) >= 0) {
                return true;
            }
        }
        return false;
    }

    // "looping" -> "loopp" -> "loop", "running" -> "runn" -> "run"
    private static String undouble(String s) {
        int n = s.length();
        if (n >= 2 && s.charAt(n - 1) == s.charAt(n - 2) && "bgmnprt".indexOf(s.charAt(n - 1)) >= 0) {
            return s.substring(0, n - 1);
        }
        return s;
    }
}
