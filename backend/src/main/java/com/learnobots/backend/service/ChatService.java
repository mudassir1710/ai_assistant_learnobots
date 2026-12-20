package com.learnobots.backend.service;

import com.learnobots.backend.dto.ChatRequest;
import com.learnobots.backend.dto.ChatResponse;
import com.learnobots.backend.dto.MessageView;
import com.learnobots.backend.dto.SessionSummary;
import com.learnobots.backend.entity.ChatMessage;
import com.learnobots.backend.repository.ChatMessageRepository;
import com.learnobots.backend.repository.ChatSessionRepository;
import com.learnobots.backend.security.ChatOwnership;
import com.learnobots.backend.security.ChatOwnership.Owner;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
public class ChatService {

    private static final int MAX_MESSAGE_LENGTH = 2000;
    private final GroqService groqService;
    private final CourseRetriever courseRetriever;
    private final ChatSessionRepository sessionRepository;
    private final ChatMessageRepository messageRepository;
    private final ChatTurnPersistence persistence;

    public ChatService(GroqService groqService,
                       CourseRetriever courseRetriever,
                       ChatSessionRepository sessionRepository,
                       ChatMessageRepository messageRepository,
                       ChatTurnPersistence persistence) {
        this.groqService = groqService;
        this.courseRetriever = courseRetriever;
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.persistence = persistence;
    }

    public ChatResponse chat(ChatRequest request, Owner owner) {
        if (request == null) {
            throw new RequestValidationException("Request body is required.");
        }
        ChatTurnPersistence.requireActive(owner);

        String message = request.message();
        if (message == null || message.isBlank()) {
            throw new RequestValidationException("Message must not be empty.");
        }
        message = message.trim();
        if (message.length() > MAX_MESSAGE_LENGTH) {
            throw new RequestValidationException(
                    "Message is too long (maximum " + MAX_MESSAGE_LENGTH + " characters).");
        }

        Long courseId = request.courseId();
        if (courseId == null) {
            throw new RequestValidationException("courseId is required.");
        }
        persistence.validate(request, owner);
        List<ChatTurn> history = request.sessionId() == null ? List.of() : loadHistory(request.sessionId());

        List<RetrievedPassage> passages = courseRetriever.retrieve(courseId, message);

        var grounded = GroundedAnswer.generate(groqService, history, message, passages);
        if (grounded.isPresent()) {
            var reply = grounded.get();
            return persistence.save(request, owner, message, reply.answer(), true, reply.sources());
        }

        // No usable evidence. Retry without the material or tentative answer in the model context.
        String answer = groqService.generateAnswer(null, history, message);
        if (passages != null && !passages.isEmpty()) {
            answer = "The retrieved course material does not provide a supported answer to this question."
                    + "\n\nThe following answer uses general knowledge.\n\n" + answer;
        }
        return persistence.save(request, owner, message, answer, false, List.of());
    }

    public List<SessionSummary> getSessions(Long learnerId, Owner owner) {
        ChatTurnPersistence.requireActive(owner);
        if (learnerId == null) {
            throw new RequestValidationException("learnerId is required.");
        }
        return sessionRepository.findByLearnerIdAndOwnerTokenHashAndOwnerExpiresAtAfterOrderByIdDesc(
                        learnerId, owner.tokenHash(), Instant.now()).stream()
                .map(s -> new SessionSummary(s.getId(), s.getCourseId(), s.getCreatedAt()))
                .toList();
    }

    public List<MessageView> getMessages(Long sessionId, Long learnerId, Owner owner) {
        ChatTurnPersistence.requireActive(owner);
        if (learnerId == null) throw ChatOwnership.denied();
        persistence.ownedSession(sessionId, learnerId, owner);
        return messageRepository.findBySessionIdOrderByIdAsc(sessionId).stream()
                .map(m -> new MessageView(m.getId(), m.getRole(), m.getContent(),
                        m.isGrounded(), m.getCreatedAt()))
                .toList();
    }

    private List<ChatTurn> loadHistory(Long sessionId) {
        List<ChatMessage> recent =
                new ArrayList<>(messageRepository.findTop6BySessionIdOrderByIdDesc(sessionId));
        Collections.reverse(recent);
        return recent.stream()
                .map(m -> new ChatTurn(m.getRole(), m.getContent()))
                .toList();
    }
}
