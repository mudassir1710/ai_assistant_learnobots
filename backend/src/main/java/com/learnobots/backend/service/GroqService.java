
package com.learnobots.backend.service;


import tools.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Service
public class GroqService {

    private final RestClient restClient;
    private final String model;
    private final String apiKey;

    public GroqService(
            @Value("${groq.api.key:}") String apiKey,
            @Value("${groq.model:openai/gpt-oss-20b}") String model) {

        this.apiKey = apiKey;
        this.model = model;

        this.restClient = RestClient.builder()
                .baseUrl("https://api.groq.com/openai/v1")
                .defaultHeader(
                        HttpHeaders.CONTENT_TYPE,
                        MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    public String generateAnswer(String userMessage) {

        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "Groq API key is not configured.");
        }

        Map<String, Object> requestBody = Map.of(
                "model", model,
                "messages", List.of(
                        Map.of(
                                "role", "system",
                                "content",
                                "You are LearnOBots, a friendly programming tutor. "
                                + "Explain concepts in simple beginner-friendly language."
                        ),
                        Map.of(
                                "role", "user",
                                "content", userMessage
                        )
                ),
                "max_completion_tokens", 500
        );

        JsonNode response = restClient.post()
                .uri("/chat/completions")
                .header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + apiKey)
                .body(requestBody)
                .retrieve()
                .body(JsonNode.class);

        if (response == null
                || !response.path("choices").isArray()
                || response.path("choices").isEmpty()) {

            throw new IllegalStateException(
                    "Groq returned an empty response.");
        }

        String answer = response.path("choices")
                .get(0)
                .path("message")
                .path("content")
                .asString();

        if (answer.isBlank()) {
            throw new IllegalStateException(
                    "Groq returned an empty answer.");
        }

        return answer;
    }
}
