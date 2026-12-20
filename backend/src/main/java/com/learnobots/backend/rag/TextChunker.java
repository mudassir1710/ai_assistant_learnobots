package com.learnobots.backend.rag;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits page text into chunks that follow sentence boundaries and overlap a little,
 * so an answer that sits across a boundary is still found in at least one chunk.
 */
public final class TextChunker {

    private final int maxChars;
    private final int overlapChars;

    public TextChunker(int maxChars, int overlapChars) {
        if (maxChars < 100) {
            throw new IllegalArgumentException("maxChars must be at least 100.");
        }
        if (overlapChars < 0 || overlapChars > maxChars / 2) {
            throw new IllegalArgumentException("overlapChars must be between 0 and maxChars / 2.");
        }
        this.maxChars = maxChars;
        this.overlapChars = overlapChars;
    }

    public List<String> split(String text) {
        if (text == null) {
            return List.of();
        }
        String clean = text.replaceAll("\\s+", " ").trim();
        if (clean.isEmpty()) {
            return List.of();
        }
        if (clean.length() <= maxChars) {
            return List.of(clean);
        }

        List<String> chunks = new ArrayList<>();
        List<String> current = new ArrayList<>();
        for (String sentence : sentences(clean)) {
            if (!current.isEmpty() && joinedLength(current) + 1 + sentence.length() > maxChars) {
                chunks.add(String.join(" ", current));
                current = overlapTail(current, sentence);
            }
            current.add(sentence);
        }
        if (!current.isEmpty()) {
            chunks.add(String.join(" ", current));
        }
        return chunks;
    }

    // Sentences, with any sentence longer than maxChars cut at word boundaries.
    private List<String> sentences(String text) {
        List<String> out = new ArrayList<>();
        for (String s : text.split("(?<=[.!?])\\s+")) {
            // Scan a bounded window without repeatedly copying the entire unprocessed suffix.
            int start = 0;
            while (s.length() - start > maxChars) {
                int end = start + maxChars;
                int cut = end;
                while (cut >= start + maxChars / 2 && s.charAt(cut) != ' ') cut--;
                if (cut < start + maxChars / 2) {
                    cut = Character.isLowSurrogate(s.charAt(end)) ? end - 1 : end;
                }
                out.add(s.substring(start, cut).trim());
                start = cut;
                while (start < s.length() && s.charAt(start) == ' ') start++;
            }
            if (start < s.length()) out.add(s.substring(start).trim());
        }
        return out;
    }

    // The last sentences of the finished chunk that fit in the overlap budget.
    private List<String> overlapTail(List<String> previous, String next) {
        List<String> tail = new ArrayList<>();
        int len = 0;
        for (int i = previous.size() - 1; i >= 0; i--) {
            String s = previous.get(i);
            int newLen = len + s.length() + (tail.isEmpty() ? 0 : 1);
            if (newLen > overlapChars || newLen + 1 + next.length() > maxChars) {
                break;
            }
            tail.add(0, s);
            len = newLen;
        }
        return tail;
    }

    private static int joinedLength(List<String> parts) {
        int len = 0;
        for (String p : parts) {
            len += p.length();
        }
        return len + Math.max(0, parts.size() - 1);
    }
}
