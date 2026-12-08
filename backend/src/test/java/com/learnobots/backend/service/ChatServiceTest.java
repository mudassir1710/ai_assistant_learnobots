package com.learnobots.backend.service;

import com.learnobots.backend.dto.ChatRequest;
import com.learnobots.backend.dto.ChatResponse;
import com.learnobots.backend.repository.CourseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class ChatServiceTest {

    private GroqService groq;
    private CourseRepository courses;
    private CourseRetriever retriever;
    private ChatService service;

    @BeforeEach
    void setUp() {
        groq = mock(GroqService.class);
        courses = mock(CourseRepository.class);
        retriever = mock(CourseRetriever.class);
        service = new ChatService(groq, courses, retriever);
    }

    @Test
    void blankMessageIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> service.chat(new ChatRequest(1L, "   ", null)));
    }

    @Test
    void unknownCourseIsRejected() {
        when(courses.existsById(99L)).thenReturn(false);
        assertThrows(NoSuchElementException.class,
                () -> service.chat(new ChatRequest(99L, "Hi", null)));
    }

    @Test
    void noPassagesMeansNotGrounded() {
        when(courses.existsById(1L)).thenReturn(true);
        when(retriever.retrieve(1L, "Hi")).thenReturn(List.of());
        when(groq.generateAnswer("Hi")).thenReturn("Hello");

        ChatResponse r = service.chat(new ChatRequest(1L, "Hi", null));

        assertFalse(r.grounded());
        assertTrue(r.sources().isEmpty());
    }

    @Test
    void passagesMeanGroundedWithSources() {
        when(courses.existsById(1L)).thenReturn(true);
        when(retriever.retrieve(1L, "loops")).thenReturn(
                List.of(new RetrievedPassage(7L, "Python Notes", 3, "for loops repeat")));
        when(groq.generateAnswer(anyString(), eq("loops"))).thenReturn("Answer");

        ChatResponse r = service.chat(new ChatRequest(1L, "loops", null));

        assertTrue(r.grounded());
        assertEquals(1, r.sources().size());
        assertEquals("Python Notes", r.sources().get(0).title());
    }
}