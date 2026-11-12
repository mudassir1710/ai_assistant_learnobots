package com.learnobots.backend.service;

import com.learnobots.backend.dto.ChatRequest;
import com.learnobots.backend.dto.ChatResponse;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ChatService {

    private static final int MAX_MESSAGE_LENGTH = 2000;

    private final GroqService groqService;

    public ChatService(GroqService groqService) {
        this.groqService = groqService;
    }

    public ChatResponse chat(ChatRequest request) {

        if (request == null) {
            throw new IllegalArgumentException("Request body is required.");
        }

        String message = request.message();

        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Message must not be empty.");
        }

        message = message.trim();

        if (message.length() > MAX_MESSAGE_LENGTH) {
            throw new IllegalArgumentException(
                    "Message is too long (maximum "
                    + MAX_MESSAGE_LENGTH + " characters).");
        }

        String answer = groqService.generateAnswer(message);

        // grounded = false: no RAG retrieval yet, so we must not
        // claim the answer is based on approved course material.
        return new ChatResponse(
                request.sessionId(),
                answer,
                false,
                List.of());
    }
}