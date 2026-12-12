package com.learnobots.backend.service;

import com.learnobots.backend.dto.ChatRequest;
import com.learnobots.backend.dto.ChatResponse;
import com.learnobots.backend.entity.ChatMessage;
import com.learnobots.backend.entity.ChatSession;
import com.learnobots.backend.entity.MessageSource;
import com.learnobots.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ChatServiceTest {

    private GroqService groq;
    private CourseRepository courses;
    private CourseRetriever retriever;
    private LearnerRepository learners;
    private ChatSessionRepository sessions;
    private ChatMessageRepository messages;
    private MessageSourceRepository sources;
    private ChatService service;

    @BeforeEach
    void setUp() {
        groq = mock(GroqService.class);
        courses = mock(CourseRepository.class);
        retriever = mock(CourseRetriever.class);
        learners = mock(LearnerRepository.class);
        sessions = mock(ChatSessionRepository.class);
        messages = mock(ChatMessageRepository.class);
        sources = mock(MessageSourceRepository.class);

        when(sessions.save(any(ChatSession.class))).thenAnswer(inv -> {
            ChatSession s = inv.getArgument(0);
            ReflectionTestUtils.setField(s, "id", 5L);
            return s;
        });
        when(messages.save(any(ChatMessage.class))).thenAnswer(inv -> inv.getArgument(0));

        service = new ChatService(groq, courses, retriever, learners,
                sessions, messages, sources);
    }

    @Test
    void blankMessageIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> service.chat(new ChatRequest(1L, "   ", null, null)));
    }

    @Test
    void unknownCourseIsRejected() {
        when(courses.existsById(99L)).thenReturn(false);
        assertThrows(NoSuchElementException.class,
                () -> service.chat(new ChatRequest(99L, "Hi", null, null)));
    }

    @Test
    void noPassagesMeansNotGroundedAndSessionIsSaved() {
        when(courses.existsById(1L)).thenReturn(true);
        when(retriever.retrieve(1L, "Hi")).thenReturn(List.of());
        when(groq.generateAnswer(isNull(), anyList(), eq("Hi"))).thenReturn("Hello");

        ChatResponse r = service.chat(new ChatRequest(1L, "Hi", null, null));

        assertFalse(r.grounded());
        assertTrue(r.sources().isEmpty());
        assertEquals(5L, r.sessionId());
        verify(messages, times(2)).save(any(ChatMessage.class));
    }

    @Test
    void passagesMeanGroundedWithSources() {
        when(courses.existsById(1L)).thenReturn(true);
        when(retriever.retrieve(1L, "loops")).thenReturn(
                List.of(new RetrievedPassage(7L, "Python Notes", 3, "for loops repeat")));
        when(groq.generateAnswer(anyString(), anyList(), eq("loops"))).thenReturn("Answer");

        ChatResponse r = service.chat(new ChatRequest(1L, "loops", null, null));

        assertTrue(r.grounded());
        assertEquals(1, r.sources().size());
        assertEquals("Python Notes", r.sources().get(0).title());
        verify(sources).save(any(MessageSource.class));
    }

    @Test
    void sessionOfAnotherLearnerIsForbidden() {
        when(courses.existsById(1L)).thenReturn(true);
        when(learners.existsById(2L)).thenReturn(true);
        ChatSession existing = new ChatSession();
        existing.setCourseId(1L);
        existing.setLearnerId(9L);
        ReflectionTestUtils.setField(existing, "id", 7L);
        when(sessions.findById(7L)).thenReturn(Optional.of(existing));

        assertThrows(ForbiddenException.class,
                () -> service.chat(new ChatRequest(1L, "Hi", 7L, 2L)));
    }
        @Test
    void notFoundMarkerFallsBackToGeneralAnswer() {
        when(courses.existsById(1L)).thenReturn(true);
        when(retriever.retrieve(1L, "overview")).thenReturn(
                List.of(new RetrievedPassage(7L, "Notes", 1, "some text")));
        when(groq.generateAnswer(anyString(), anyList(), eq("overview")))
                .thenReturn("[[NOT_FOUND]]");
        when(groq.generateAnswer(isNull(), anyList(), eq("overview")))
                .thenReturn("A general answer");

        ChatResponse r = service.chat(new ChatRequest(1L, "overview", null, null));

        assertFalse(r.grounded());
        assertTrue(r.sources().isEmpty());
        assertEquals("A general answer", r.answer());
    }
}