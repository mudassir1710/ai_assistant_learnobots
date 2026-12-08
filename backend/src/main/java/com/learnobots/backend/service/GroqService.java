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

        this.apiKey = (apiKey == null) ? "" : apiKey.trim();        this.model = model;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(30));

        this.restClient = RestClient.builder()
                .baseUrl("https://api.groq.com/openai/v1")
                .requestFactory(factory)
                .defaultHeader(
                        HttpHeaders.CONTENT_TYPE,
                        MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    public String generateAnswer(String userMessage) {
        return generateAnswer(DEFAULT_SYSTEM_PROMPT, userMessage);
    }

    public String generateAnswer(String systemPrompt, String userMessage) {

        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Groq API key is not configured.");
        }

        Map<String, Object> requestBody = Map.of(
                "model", model,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userMessage)
                ),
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
            // Timeouts, connection errors, 401/404/5xx all end up here.
            throw new IllegalStateException("Groq request failed.", e);
        } catch (IllegalArgumentException e) {
            // For example a bad header value. Never pass this text to the client.
            throw new IllegalStateException("Groq request could not be built.", e);
        }

        if (response == null
                || !response.path("choices").isArray()
                || response.path("choices").isEmpty()) {
            throw new IllegalStateException("Groq returned an empty response.");
        }

        String answer = response.path("choices")
                .get(0)
                .path("message")
                .path("content")
                .asString();

        if (answer.isBlank()) {
            throw new IllegalStateException("Groq returned an empty answer.");
        }

        return answer;
    }
}