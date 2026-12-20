package com.learnobots.backend.controller;

import com.learnobots.backend.dto.ChatRequest;
import com.learnobots.backend.dto.ChatResponse;
import com.learnobots.backend.dto.MessageView;
import com.learnobots.backend.dto.SessionSummary;
import com.learnobots.backend.security.ChatOwnership;
import com.learnobots.backend.service.AiRateLimitException;
import com.learnobots.backend.service.ChatService;
import com.learnobots.backend.service.ForbiddenException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@CrossOrigin(origins = ChatOwnership.DEV_ORIGIN, allowCredentials = "true",
        allowedHeaders = HttpHeaders.CONTENT_TYPE)
@RestController
@RequestMapping("/api/chat")
public class ChatController {
    private static final Logger log = LoggerFactory.getLogger(ChatController.class);
    private final ChatService chatService;
    private final ChatOwnership ownership;

    public ChatController(ChatService chatService, ChatOwnership ownership) {
        this.chatService = chatService;
        this.ownership = ownership;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ChatResponse> chat(@RequestBody ChatRequest request, HttpServletRequest http) {
        HttpHeaders headers = new HttpHeaders();
        var owner = ownership.forPost(http, request.sessionId() == null, headers);
        ChatResponse reply = chatService.chat(request, owner);
        // Do not send a new cookie if validation, generation or persistence failed.
        return ResponseEntity.ok().headers(headers).cacheControl(CacheControl.noStore()).body(reply);
    }

    @GetMapping("/sessions")
    public ResponseEntity<List<SessionSummary>> sessions(
            @RequestParam("learnerId") Long learnerId, HttpServletRequest http) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(chatService.getSessions(learnerId, ownership.requireOwner(http)));
    }

    @GetMapping("/sessions/{sessionId}/messages")
    public ResponseEntity<List<MessageView>> messages(
            @PathVariable("sessionId") Long sessionId,
            @RequestParam(value = "learnerId", required = false) Long learnerId,
            HttpServletRequest http) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(chatService.getMessages(sessionId, learnerId, ownership.requireOwner(http)));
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
