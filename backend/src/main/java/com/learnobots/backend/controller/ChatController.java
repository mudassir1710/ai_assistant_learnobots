package com.learnobots.backend.controller;

import com.learnobots.backend.dto.ChatRequest;
import com.learnobots.backend.dto.ChatResponse;
import com.learnobots.backend.dto.MessageView;
import com.learnobots.backend.dto.SessionSummary;
import com.learnobots.backend.security.ChatOwnership;
import com.learnobots.backend.service.ChatService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/chat")
public class ChatController {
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
}
