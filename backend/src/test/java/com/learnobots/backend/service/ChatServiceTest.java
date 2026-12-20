package com.learnobots.backend.service;

import com.learnobots.backend.dto.ChatRequest;
import com.learnobots.backend.dto.ChatResponse;
import com.learnobots.backend.dto.SourceReference;
import com.learnobots.backend.entity.ChatMessage;
import com.learnobots.backend.entity.ChatSession;
import com.learnobots.backend.entity.MessageSource;
import com.learnobots.backend.entity.Course;
import com.learnobots.backend.entity.Material;
import org.springframework.dao.DataIntegrityViolationException;
import com.learnobots.backend.repository.*;
import com.learnobots.backend.security.ChatOwnership.Owner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ChatServiceTest {

    private final Owner owner = new Owner(new byte[32], Instant.now().plusSeconds(3600));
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

        when(courses.findForShareById(1L)).thenReturn(Optional.of(new Course()));
        MaterialRepository materials = mock(MaterialRepository.class);
        Material material = new Material();
        material.setCourseId(1L);
        material.setTitle("Python Notes");
        material.setFileType("pdf");
        material.setPageCount(3);
        when(materials.findForChatById(7L)).thenReturn(Optional.of(material));
        service = new ChatService(groq, retriever, sessions, messages,
                new ChatTurnPersistence(courses, learners, sessions, messages, sources, materials));
    }

    @Test
    void blankMessageIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> service.chat(new ChatRequest(1L, "   ", null, null), owner));
    }

    @Test
    void unknownCourseIsRejected() {
        when(courses.existsById(99L)).thenReturn(false);
        assertThrows(NoSuchElementException.class,
                () -> service.chat(new ChatRequest(99L, "Hi", null, null), owner));
    }

    @Test
    void noPassagesMeansNotGroundedAndSessionIsSaved() {
        when(courses.existsById(1L)).thenReturn(true);
        when(retriever.retrieve(1L, "Hi")).thenReturn(List.of());
        when(groq.generateAnswer(isNull(), anyList(), eq("Hi"))).thenReturn("Hello");

        ChatResponse r = service.chat(new ChatRequest(1L, "Hi", null, null), owner);

        var saved = ArgumentCaptor.forClass(ChatSession.class);
        verify(sessions).save(saved.capture());
        assertArrayEquals(owner.tokenHash(), saved.getValue().getOwnerTokenHash());
        assertEquals(owner.expiresAt(), saved.getValue().getOwnerExpiresAt());
        assertEquals(1L, saved.getValue().getCourseId());
        assertNull(saved.getValue().getLearnerId());
        assertEquals("Hello", r.answer());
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
        when(groq.generateAnswer(anyString(), anyList(), eq("loops"))).thenReturn("""
                {"answer":"Loops repeat.","evidence":[{"passage":1,"quote":"for loops repeat"}]}
                """);

        ChatResponse r = service.chat(new ChatRequest(1L, "loops", null, null), owner);

        assertTrue(r.grounded());
        assertEquals(1, r.sources().size());
        assertEquals("Python Notes", r.sources().get(0).title());
        verify(sources).save(any(MessageSource.class));
    }

    @Test
    void onlyCitedPagesAreSavedOnceAndUseTheLockedTitle() {
        when(courses.existsById(1L)).thenReturn(true);
        when(retriever.retrieve(1L, "loops")).thenReturn(List.of(
                new RetrievedPassage(7L, "Old title", 1, "loops repeat instructions"),
                new RetrievedPassage(7L, "Old title", 1, "loops repeat blocks"),
                new RetrievedPassage(7L, "Old title", 2, "loops with break")));
        when(groq.generateAnswer(anyString(), anyList(), eq("loops"))).thenReturn("""
                {"answer":"Loops repeat instructions.","evidence":[
                    {"passage":1,"quote":"loops repeat instructions"},
                    {"passage":2,"quote":"loops repeat blocks"},
                    {"passage":1,"quote":"loops repeat instructions"}]}
                """);

        ChatResponse response = service.chat(new ChatRequest(1L, "loops", null, null), owner);

        assertTrue(response.grounded());
        assertEquals("Loops repeat instructions.", response.answer());
        assertEquals(List.of(new SourceReference(7L, "Python Notes", 1)), response.sources());
        var source = ArgumentCaptor.forClass(MessageSource.class);
        verify(sources).save(source.capture());
        assertEquals(7L, source.getValue().getMaterialId());
        assertEquals(1, source.getValue().getPage());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "General speculation",
            "{\"answer\":\"Loops repeat\",\"evidence\":[]}",
            "{\"answer\":\"Loops repeat\",\"evidence\":[{\"passage\":2,\"quote\":\"loops repeat\"}]}",
            "{\"answer\":\"Loops repeat\",\"evidence\":[{\"passage\":1,\"quote\":\"loops always repeat twice\"}]}",
            "{\"answer\":\"Paris\",\"evidence\":[{\"passage\":1,\"quote\":\"loops repeat\"}]}",
            "{\"answer\":\"Loops are planets\",\"evidence\":[{\"passage\":1,\"quote\":\"loops repeat\"}]}",
            "{\"answer\":\"Loops repeat\",\"evidence\":[{\"passage\":1,\"quote\":\"loops\"}]}",
            "{\"answer\":\"Water freezes\",\"evidence\":[{\"passage\":1,\"quote\":\"Water freezes\"}]}",
            "{\"answer\":\"Loops repeat\",\"evidence\":[{\"passage\":1,\"quote\":\"loops repeat\"}]} trailing"
    })
    void unsupportedEvidenceTriggersUncitedFallbackWithoutReusingDocumentText(String reply) {
        when(courses.existsById(1L)).thenReturn(true);
        when(retriever.retrieve(1L, "loops")).thenReturn(List.of(
                new RetrievedPassage(7L, "Notes", 1, "loops repeat. Water freezes.")));
        when(groq.generateAnswer(anyString(), anyList(), eq("loops"))).thenReturn(reply);
        when(groq.generateAnswer(null, List.of(), "loops")).thenReturn("General answer");

        var result = service.chat(new ChatRequest(1L, "loops", null, null), owner);

        assertFalse(result.grounded());
        assertTrue(result.sources().isEmpty());
        assertTrue(result.answer().startsWith("The retrieved course material does not provide a supported answer"));
        assertTrue(result.answer().endsWith("general knowledge.\n\nGeneral answer"));
        verifyNoInteractions(sources);
        var saved = ArgumentCaptor.forClass(ChatMessage.class);
        verify(messages, times(2)).save(saved.capture());
        assertEquals(List.of("loops", result.answer()), saved.getAllValues().stream().map(ChatMessage::getContent).toList());
    }

    @Test
    void invalidPageAtCommitRejectsTurnInsteadOfReturningIncorrectCitation() {
        when(courses.existsById(1L)).thenReturn(true);
        when(retriever.retrieve(1L, "loops")).thenReturn(List.of(
                new RetrievedPassage(7L, "Notes", 4, "loops repeat")));
        when(groq.generateAnswer(anyString(), anyList(), eq("loops"))).thenReturn("""
                {"answer":"Loops repeat","evidence":[{"passage":1,"quote":"loops repeat"}]}
                """);
        assertThrows(NoSuchElementException.class,
                () -> service.chat(new ChatRequest(1L, "loops", null, null), owner));
        verifyNoInteractions(sources);
    }

    private ChatSession existingSession(Long learnerId) {
        ChatSession existing = new ChatSession();
        existing.setCourseId(1L);
        existing.setLearnerId(learnerId);
        existing.setOwnership(owner.tokenHash(), owner.expiresAt());
        ReflectionTestUtils.setField(existing, "id", 7L);
        when(sessions.findById(7L)).thenReturn(Optional.of(existing));
        when(sessions.findForUpdateById(7L)).thenReturn(Optional.of(existing));
        return existing;
    }

    @ParameterizedTest
    @CsvSource({"9,2,1", "9,,1", ",2,1", ",,2", "9,9,2"})
    void cannotChangeLearnerOrCourse(Long stored, Long supplied, Long course) {
        existingSession(stored);
        assertThrows(ForbiddenException.class,
                () -> service.chat(new ChatRequest(course, "Hi", 7L, supplied), owner));
        verifyNoInteractions(courses, learners);
        assertNoChatWork();
    }

    @Test
    void legacyIncompleteAndExpiredRowsStayInaccessibleEvenWithAnActiveCookie() {
        ChatSession existing = existingSession(9L);
        existing.setOwnership(null, null);
        assertAccessDenied();
        existing.setOwnership(owner.tokenHash(), null);
        assertAccessDenied();
        existing.setOwnership(null, owner.expiresAt());
        assertAccessDenied();
        existing.setOwnership(owner.tokenHash(), Instant.now().minusSeconds(1));
        assertAccessDenied();
        existing.setOwnership(owner.tokenHash(), owner.expiresAt());
        when(sessions.findById(7L)).thenReturn(Optional.empty());
        assertAccessDenied();
    }

    private void assertAccessDenied() {
        assertThrows(ForbiddenException.class,
                () -> service.chat(new ChatRequest(1L, "Hi", 7L, 9L), owner));
        assertThrows(ForbiddenException.class, () -> service.getMessages(7L, 9L, owner));
        assertNoChatWork();
    }

    private void assertNoChatWork() {
        verifyNoInteractions(messages, retriever, groq, sources);
        verify(sessions, never()).save(any());
    }

    @Test
    void failedGenerationLeavesNoEmptySession() {
        when(courses.existsById(1L)).thenReturn(true);
        when(groq.generateAnswer(isNull(), anyList(), eq("Hi")))
                .thenThrow(new IllegalStateException("Offline"));
        assertThrows(IllegalStateException.class,
                () -> service.chat(new ChatRequest(1L, "Hi", null, null), owner));
        verifyNoInteractions(sessions, messages, sources);
    }

    @Test
    void failedCitationWritePropagatesInsteadOfReturningSuccess() {
        when(courses.existsById(1L)).thenReturn(true);
        when(retriever.retrieve(1L, "Hi")).thenReturn(List.of(new RetrievedPassage(7L, "Notes", 1, "Hi greeting")));
        when(groq.generateAnswer(anyString(), anyList(), eq("Hi"))).thenReturn("""
                {"answer":"Hi is a greeting.","evidence":[{"passage":1,"quote":"Hi greeting"}]}
                """);
        when(sources.save(any())).thenThrow(new DataIntegrityViolationException("synthetic failure"));
        assertThrows(DataIntegrityViolationException.class,
                () -> service.chat(new ChatRequest(1L, "Hi", null, null), owner));
        verify(messages, times(2)).save(any());
    }

    @Test
    void missingCourseOrLearnerAfterGenerationPreventsNewSession() {
        when(courses.existsById(1L)).thenReturn(true);
        when(learners.existsById(9L)).thenReturn(true);
        when(learners.findForShareById(9L)).thenReturn(Optional.empty());
        when(groq.generateAnswer(isNull(), anyList(), eq("Hi"))).thenReturn("Answer");
        assertThrows(NoSuchElementException.class,
                () -> service.chat(new ChatRequest(1L, "Hi", null, 9L), owner));
        verify(learners).findForShareById(9L);

        when(courses.findForShareById(1L)).thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class,
                () -> service.chat(new ChatRequest(1L, "Hi", null, null), owner));
        verify(groq, times(2)).generateAnswer(isNull(), anyList(), eq("Hi"));
        verifyNoInteractions(sessions, messages, sources);
    }

    @Test
    void changedOwnerDuringGenerationPreventsContinuation() {
        existingSession(null);
        when(courses.existsById(1L)).thenReturn(true);
        when(sessions.findForUpdateById(7L)).thenReturn(Optional.of(new ChatSession()));
        when(groq.generateAnswer(isNull(), anyList(), eq("Hi"))).thenReturn("Answer");
        assertThrows(ForbiddenException.class,
                () -> service.chat(new ChatRequest(1L, "Hi", 7L, null), owner));
        verify(groq).generateAnswer(isNull(), anyList(), eq("Hi"));
        verify(messages, never()).save(any());
    }

    @Test
    void failedFallbackDoesNotSaveTheMarkerOrQuestion() {
        when(courses.existsById(1L)).thenReturn(true);
        when(retriever.retrieve(1L, "Hi")).thenReturn(List.of(new RetrievedPassage(7L, "Notes", 1, "Hi")));
        when(groq.generateAnswer(anyString(), anyList(), eq("Hi"))).thenReturn("[[NOT_FOUND]]");
        when(groq.generateAnswer(isNull(), anyList(), eq("Hi"))).thenThrow(new IllegalStateException());
        assertThrows(IllegalStateException.class,
                () -> service.chat(new ChatRequest(1L, "Hi", null, null), owner));
        verifyNoInteractions(sessions, messages, sources);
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

        ChatResponse r = service.chat(new ChatRequest(1L, "overview", null, null), owner);

        assertFalse(r.grounded());
        assertTrue(r.sources().isEmpty());
        assertTrue(r.answer().contains("course material does not provide a supported answer"));
        assertTrue(r.answer().endsWith("A general answer"));
        verifyNoInteractions(sources);
    }
}
