package com.learnobots.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GroqServiceTest {
    private MockRestServiceServer server;
    private GroqService groq;

    @BeforeEach
    void setup() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        groq = new GroqService("synthetic", "test", builder.build());
    }

    @Test
    void missingConfigurationDoesNotAttemptARequest() {
        assertThrows(AiUnavailableException.class, () -> new GroqService("", "test").generateAnswer("Hi"));
    }

    @Test
    void rateLimitHasItsOwnStatus() {
        server.expect(requestTo("/chat/completions"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).body("private"));
        assertThrows(AiRateLimitException.class, () -> groq.generateAnswer("Hi"));
        server.verify();
    }

    @Test
    void authenticationFailureDiscardsProviderBody() {
        server.expect(requestTo("/chat/completions")).andRespond(withStatus(HttpStatus.UNAUTHORIZED).body("private"));
        var failure = assertThrows(AiUnavailableException.class, () -> groq.generateAnswer("Hi"));
        assertFalse(failure.getMessage().contains("private"));
        assertNull(failure.getCause());
    }

    @Test
    void socketTimeoutIsUnavailable() {
        server.expect(requestTo("/chat/completions")).andRespond(withException(new SocketTimeoutException("private")));
        assertThrows(AiUnavailableException.class, () -> groq.generateAnswer("Hi"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{", "{\"choices\":[{\"message\":{\"content\":null}}]}"})
    void malformedOrEmptyAnswerIsUnavailable(String body) {
        server.expect(requestTo("/chat/completions")).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
        assertThrows(AiUnavailableException.class, () -> groq.generateAnswer("Hi"));
    }

    @Test
    void returnsTheAnswer() {
        server.expect(requestTo("/chat/completions")).andRespond(withSuccess("""
                {"choices":[{"message":{"content":"Hello"}}]}
                """, MediaType.APPLICATION_JSON));
        assertEquals("Hello", groq.generateAnswer("Hi"));
    }
}
