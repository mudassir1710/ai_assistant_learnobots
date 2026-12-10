package com.learnobots.backend.service;

import tools.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class GroqService {

    private static final String DEFAULT_SYSTEM_PROMPT =
            "You are LearnOBots, a friendly programming tutor. "
            + "Explain concepts in simple beginner-friendly language. "
            + "Keep every answer under 200 words and finish your last sentence.";

    private final RestClient restClient;
    private final String model;
    private final String apiKey;

    public GroqService(
            @Value("${groq.api.key:}") String apiKey,
            @Value("${groq.model:openai/gpt-oss-20b}") String model) {

        this.apiKey = (apiKey == null) ? "" : apiKey.trim();
        this.model = model;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(30));

        this.restClient = RestClient.builder()
                .baseUrl("https://api.groq.com/openai/v1")
                .requestFactory(factory)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    public String generateAnswer(String userMessage) {
        return generateAnswer(null, List.of(), userMessage);
    }

    public String generateAnswer(String systemPrompt, String userMessage) {
        return generateAnswer(systemPrompt, List.of(), userMessage);
    }

    public String generateAnswer(String systemPrompt, List<ChatTurn> history, String userMessage) {

        if (apiKey.isBlank()) {
            throw new IllegalStateException("Groq API key is not configured.");
        }

        String system = (systemPrompt == null || systemPrompt.isBlank())
                ? DEFAULT_SYSTEM_PROMPT : systemPrompt;

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", system));
        for (ChatTurn turn : history) {
            String role = "student".equals(turn.role()) ? "user" : "assistant";
            messages.add(Map.of("role", role, "content", turn.content()));
        }
        messages.add(Map.of("role", "user", "content", userMessage));

        Map<String, Object> requestBody = Map.of(
                "model", model,
                "messages", messages,
                "max_completion_tokens", 500
        );

        JsonNode response;
        try {
            response = restClient.post()
                    .uri("/chat/completions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .body(requestBody)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new AiRateLimitException("Groq rate limit reached.");
        } catch (RestClientException e) {
            throw new IllegalStateException("Groq request failed.", e);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Groq request could not be built.", e);
        }

        if (response == null
                || !response.path("choices").isArray()
                || response.path("choices").isEmpty()) {
            throw new IllegalStateException("Groq returned an empty response.");
        }

        String answer = response.path("choices").get(0)
                .path("message").path("content").asString();

        if (answer.isBlank()) {
            throw new IllegalStateException("Groq returned an empty answer.");
        }
        return answer;
    }
}