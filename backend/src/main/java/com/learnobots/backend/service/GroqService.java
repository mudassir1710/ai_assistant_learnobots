package com.learnobots.backend.service;

import tools.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class GroqService {

    private static final Logger log = LoggerFactory.getLogger(GroqService.class);
    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    static final Duration READ_TIMEOUT = Duration.ofSeconds(30);

    private static final String DEFAULT_SYSTEM_PROMPT =
            "You are LearnOBots, a friendly programming tutor. "
            + "Explain concepts in simple beginner-friendly language. "
            + "Keep every answer under 200 words and finish your last sentence.";

    private final RestClient restClient;
    private final String model;
    private final String apiKey;

    @Autowired
    public GroqService(
            @Value("${groq.api.key:}") String apiKey,
            @Value("${groq.model:openai/gpt-oss-20b}") String model) {

        this(apiKey, model, client());
    }

    GroqService(String apiKey, String model, RestClient restClient) {
        this.restClient = restClient;
        this.apiKey = (apiKey == null) ? "" : apiKey.trim();
        this.model = model;
    }

    private static RestClient client() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(CONNECT_TIMEOUT);
        factory.setReadTimeout(READ_TIMEOUT);

        return RestClient.builder()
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
            throw unavailable("AI service is not configured.");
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
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 429) {
                log.warn("AI provider rate limit reached");
                throw new AiRateLimitException("Groq rate limit reached.");
            }
            throw unavailable("AI provider returned HTTP " + e.getStatusCode().value());
        } catch (RestClientException | IllegalArgumentException e) {
            throw unavailable("AI request failed (" + e.getClass().getSimpleName() + ")");
        }

        JsonNode content = response == null ? null
                : response.path("choices").path(0).path("message").path("content");
        if (content == null || !content.isString() || content.asString().isBlank()) {
            throw unavailable("AI provider returned no usable answer.");
        }
        return content.asString();
    }

    private static AiUnavailableException unavailable(String diagnostic) {
        // Keep provider bodies, credentials and nested transport errors out of the logs.
        log.warn("{}", diagnostic);
        return new AiUnavailableException(diagnostic);
    }
}
