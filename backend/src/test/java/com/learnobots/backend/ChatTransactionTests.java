package com.learnobots.backend;

import com.learnobots.backend.dto.ChatRequest;
import com.learnobots.backend.entity.ChatMessage;
import com.learnobots.backend.entity.Course;
import com.learnobots.backend.entity.Material;
import com.learnobots.backend.repository.*;
import com.learnobots.backend.security.ChatOwnership.Owner;
import com.learnobots.backend.service.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Deliberately no test transaction. Each read after chat() sees committed MySQL data.
@SprintMysqlTest
class ChatTransactionTests {
    @Autowired ChatService chat;
    @Autowired CourseAdminService admin;
    @Autowired CourseRepository courses;
    @Autowired MaterialRepository materials;
    @Autowired ChatSessionRepository sessions;
    @Autowired ChatMessageRepository messages;
    @Autowired MessageSourceRepository sources;
    @MockitoBean GroqService groq;
    @MockitoBean HybridCourseRetriever retriever;

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void secondCitationFailureRollsBackOnlyTheCurrentTurn(boolean existing) {
        byte[] hash = new byte[32];
        new SecureRandom().nextBytes(hash);
        Owner owner = new Owner(hash, Instant.now().plusSeconds(3600));
        Long courseId = courses.save(new Course("Rollback fixture", "")).getId();
        try {
            Material notes = new Material();
            notes.setCourseId(courseId);
            notes.setTitle("Notes");
            notes.setFileType("txt");
            notes.setPageCount(1);
            Long materialId = materials.save(notes).getId();
            var valid = new RetrievedPassage(materialId, "Notes", 1, "first and second response");
            when(retriever.retrieve(courseId, "first")).thenReturn(List.of(valid));
            // The second material disappeared during generation. The first citation and
            // both messages use IDENTITY inserts before this lookup fails.
            when(retriever.retrieve(courseId, "second")).thenReturn(List.of(valid,
                    new RetrievedPassage(Long.MAX_VALUE, "Removed", 2, "second response")));
            when(groq.generateAnswer(anyString(), anyList(), anyString())).thenAnswer(call -> {
                assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
                return call.getArgument(2).equals("first") ? """
                        {"answer":"response","evidence":[{"passage":1,"quote":"first and second response"}]}
                        """ : """
                        {"answer":"response","evidence":[{"passage":1,"quote":"second response"},
                                                        {"passage":2,"quote":"second response"}]}
                        """;
            });

            Long id = existing ? chat.chat(new ChatRequest(courseId, "first", null, null), owner).sessionId() : null;
            long beforeMessages = messages.count();
            long beforeSources = sources.count();
            var request = new ChatRequest(courseId, "second", id, null);
            var error = assertThrows(NoSuchElementException.class, () -> chat.chat(request, owner));
            assertEquals("Material not found.", error.getMessage());
            assertEquals(beforeMessages, messages.count());
            assertEquals(beforeSources, sources.count());
            var remaining = sessions.findByCourseId(courseId);
            assertEquals(existing ? 1 : 0, remaining.size());
            if (existing) {
                assertEquals(id, remaining.getFirst().getId());
                var history = messages.findBySessionIdOrderByIdAsc(id);
                assertEquals(List.of("first", "response"), history.stream().map(ChatMessage::getContent).toList());
                var citations = sources.findByMessageId(history.getLast().getId());
                assertEquals(1, citations.size());
                assertEquals(materialId, citations.getFirst().getMaterialId());
            }
        } finally {
            admin.delete(courseId);
        }
    }
}
