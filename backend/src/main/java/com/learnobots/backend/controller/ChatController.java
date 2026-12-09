package com.learnobots.backend.controller;

import com.learnobots.backend.dto.ChatRequest;
import com.learnobots.backend.dto.ChatResponse;
import com.learnobots.backend.dto.MessageView;
import com.learnobots.backend.dto.SessionSummary;
import com.learnobots.backend.service.AiRateLimitException;
import com.learnobots.backend.service.ChatService;
import com.learnobots.backend.service.ForbiddenException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@CrossOrigin(origins = "http://localhost:5173")
@RestController
@RequestMapping("/api/chat")
public class ChatController {
    private static final Logger log = LoggerFactory.getLogger(ChatController.class);
    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping
    public ChatResponse chat(@RequestBody ChatRequest request) {
        return chatService.chat(request);
    }

    @GetMapping("/sessions")
    public List<SessionSummary> sessions(@RequestParam("learnerId") Long learnerId) {
        return chatService.getSessions(learnerId);
    }

    @GetMapping("/sessions/{sessionId}/messages")
    public List<MessageView> messages(
            @PathVariable("sessionId") Long sessionId,
            @RequestParam(value = "learnerId", required = false) Long learnerId) {
        return chatService.getMessages(sessionId, learnerId);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> notFound(NoSuchElementException e) {
        return error(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<Map<String, String>> forbidden(ForbiddenException e) {
        return error(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler(AiRateLimitException.class)
    public ResponseEntity<Map<String, String>> rateLimit(AiRateLimitException e) {
        return error(HttpStatus.TOO_MANY_REQUESTS,
                "Too many requests. Please wait a moment and try again.");
    }

        @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> unavailable(IllegalStateException e) {
        log.error("AI service problem: {}", e.getMessage(), e);
        return error(HttpStatus.SERVICE_UNAVAILABLE,
                "The AI service is unavailable right now.");
    }

    private ResponseEntity<Map<String, String>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}