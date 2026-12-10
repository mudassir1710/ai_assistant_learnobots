package com.learnobots.backend.service;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.junit.jupiter.api.Test;

public class GroqServiceLiveTest {

    @Test
    void realGroqCallReturnsAnAnswer() {
        String apiKey = System.getenv("GROQ_API_KEY");

        // If there is no key, SKIP the test instead of failing the build.
        assumeTrue(apiKey != null && !apiKey.isBlank(),
                "GROQ_API_KEY not set - skipping live Groq test");

        GroqService service =
                new GroqService(apiKey, "openai/gpt-oss-20b");

        String answer = service.generateAnswer(
                "Explain a Python for loop in two sentences.");

        System.out.println("=== GROQ ANSWER ===");
        System.out.println(answer);
        System.out.println("===================");
    }
}