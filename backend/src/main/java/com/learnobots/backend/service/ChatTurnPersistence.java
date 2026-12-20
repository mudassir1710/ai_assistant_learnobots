package com.learnobots.backend.service;

import com.learnobots.backend.dto.ChatRequest;
import com.learnobots.backend.dto.ChatResponse;
import com.learnobots.backend.dto.SourceReference;
import com.learnobots.backend.entity.ChatMessage;
import com.learnobots.backend.entity.ChatSession;
import com.learnobots.backend.entity.MessageSource;
import com.learnobots.backend.repository.*;
import com.learnobots.backend.security.ChatOwnership;
import com.learnobots.backend.security.ChatOwnership.Owner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;

@Service
public class ChatTurnPersistence {
    private final CourseRepository courses;
    private final LearnerRepository learners;
    private final ChatSessionRepository sessionRepository;
    private final ChatMessageRepository messageRepository;
    private final MessageSourceRepository sources;
    private final MaterialRepository materials;

    public ChatTurnPersistence(CourseRepository courses, LearnerRepository learners,
                               ChatSessionRepository sessionRepository, ChatMessageRepository messageRepository,
                               MessageSourceRepository sources, MaterialRepository materials) {
        this.courses = courses;
        this.learners = learners;
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.sources = sources;
        this.materials = materials;
    }

    void validate(ChatRequest request, Owner owner) {
        if (request.sessionId() != null) {
            ChatSession session = ownedSession(request.sessionId(), request.learnerId(), owner);
            if (!request.courseId().equals(session.getCourseId())) throw ChatOwnership.denied();
        }
        if (!courses.existsById(request.courseId())) throw new NoSuchElementException("Course not found.");
        requireLearner(request.learnerId());
    }

    // Only entered after generation (including any fallback) has succeeded.
    @Transactional
    public ChatResponse save(ChatRequest request, Owner owner, String question, String answer,
                             boolean grounded, List<SourceReference> references) {
        boolean hasSources = !references.isEmpty();
        if (grounded != hasSources) {
            throw new IllegalStateException("Grounding and source references must agree.");
        }
        Long courseId = request.courseId();
        // Course and material deletion take exclusive locks before enumerating dependent rows.
        courses.findForShareById(courseId).orElseThrow(() -> new NoSuchElementException("Course not found."));
        // Hold the learner through the write so a concurrent deletion cannot miss this turn.
        if (request.learnerId() != null && learners.findForShareById(request.learnerId()).isEmpty()) {
            throw new NoSuchElementException("Learner not found.");
        }
        ChatSession session;
        if (request.sessionId() == null) {
            requireActive(owner);
            session = new ChatSession();
            session.setCourseId(courseId);
            session.setLearnerId(request.learnerId());
            session.setOwnership(owner.tokenHash(), owner.expiresAt());
            session = sessionRepository.save(session);
        } else {
            // Serialize the two inserts per session so concurrent replies cannot interleave.
            session = sessionRepository.findForUpdateById(request.sessionId()).orElseThrow(ChatOwnership::denied);
            requireActive(owner);
            checkOwner(session, request.learnerId(), owner);
            if (!courseId.equals(session.getCourseId())) throw ChatOwnership.denied();
        }

        saveMessage(session.getId(), "student", question, false);
        ChatMessage reply = saveMessage(session.getId(), "assistant", answer, grounded);
        var verified = new LinkedHashSet<SourceReference>();
        for (SourceReference reference : references) {
            var material = materials.findForChatById(reference.resourceId())
                    .filter(m -> IndexedPassage.validSource(m, courseId, reference.page()))
                    .orElseThrow(() -> new NoSuchElementException("Material not found."));
            // A concurrent rename may have changed the title since retrieval.
            if (!verified.add(new SourceReference(reference.resourceId(), material.getTitle(), reference.page()))) {
                continue;
            }
            MessageSource source = new MessageSource();
            source.setMessageId(reply.getId());
            source.setMaterialId(reference.resourceId());
            source.setPage(reference.page());
            sources.save(source);
        }
        return new ChatResponse(session.getId(), answer, grounded, List.copyOf(verified));
    }

    private void requireLearner(Long learnerId) {
        if (learnerId != null && !learners.existsById(learnerId)) {
            throw new NoSuchElementException("Learner not found.");
        }
    }

    static void requireActive(Owner owner) {
        if (owner == null || owner.tokenHash() == null || owner.expiresAt() == null
                || !owner.expiresAt().isAfter(Instant.now())) {
            throw ChatOwnership.denied();
        }
    }

    ChatSession ownedSession(Long sessionId, Long learnerId, Owner owner) {
        return checkOwner(sessionRepository.findById(sessionId).orElseThrow(ChatOwnership::denied), learnerId, owner);
    }

    private ChatSession checkOwner(ChatSession session, Long learnerId, Owner owner) {
        if (session.getOwnerTokenHash() == null || session.getOwnerExpiresAt() == null
                || !session.getOwnerExpiresAt().isAfter(Instant.now())
                || !MessageDigest.isEqual(session.getOwnerTokenHash(), owner.tokenHash())
                || !Objects.equals(session.getLearnerId(), learnerId)) {
            throw ChatOwnership.denied();
        }
        return session;
    }

    private ChatMessage saveMessage(Long sessionId, String role, String content, boolean grounded) {
        ChatMessage m = new ChatMessage();
        m.setSessionId(sessionId);
        m.setRole(role);
        m.setContent(content);
        m.setGrounded(grounded);
        return messageRepository.save(m);
    }
}
