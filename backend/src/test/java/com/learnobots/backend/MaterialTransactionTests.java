package com.learnobots.backend;

import com.learnobots.backend.dto.ChatRequest;
import com.learnobots.backend.dto.SourceReference;
import com.learnobots.backend.entity.ChatMessage;
import com.learnobots.backend.entity.Course;
import com.learnobots.backend.entity.Progress;
import com.learnobots.backend.repository.*;
import com.learnobots.backend.security.ChatOwnership.Owner;
import com.learnobots.backend.service.ChatTurnPersistence;
import com.learnobots.backend.service.CourseAdminService;
import com.learnobots.backend.service.MaterialService;
import com.learnobots.backend.service.MaterialFiles;
import com.learnobots.backend.rag.HashingEmbedder;
import com.learnobots.backend.rag.TextChunker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Use real commit boundaries and a fresh directory. Only the test-created course is removed.
@SprintMysqlTest
class MaterialTransactionTests {
    @TempDir static Path directory;

    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry properties) {
        properties.add("materials.storage.dir", () -> directory.toString());
    }

    @Autowired TransactionTemplate transactions;
    @Autowired MaterialService service;
    @Autowired MaterialFiles files;
    @Autowired CourseAdminService admin;
    @Autowired ChatTurnPersistence turns;
    @Autowired CourseRepository courses;
    @Autowired MaterialRepository materials;
    @Autowired MaterialChunkRepository chunks;
    @Autowired ProgressRepository progress;
    @Autowired ChatSessionRepository sessions;
    @Autowired ChatMessageRepository messages;
    @Autowired MessageSourceRepository sources;

    private Long upload(Long courseId) {
        return service.upload(courseId, "Notes", new MockMultipartFile("file", "notes.txt",
                "text/plain", "Loop instructions".getBytes(StandardCharsets.UTF_8))).id();
    }

    @Test
    void indexingFailureSurvivesCommitAndTheRetainedMaterialCanBeDeleted() throws IOException {
        var embedder = mock(HashingEmbedder.class);
        when(embedder.embed(anyString())).thenThrow(new IllegalStateException("synthetic"));
        var failing = new MaterialService(courses, materials, chunks, progress, sources,
                new TextChunker(900, 150), embedder, files);
        Long courseId = courses.save(new Course("Synthetic indexing failure", "")).getId();
        try {
            var input = new MockMultipartFile("file", "notes.txt", "text/plain", new byte[]{65});
            Long id = transactions.execute(tx -> failing.upload(courseId, null, input).id());
            assertTrue(service.get(id).indexingFailed());
            assertTrue(chunks.findByCourseId(courseId).isEmpty());
            Path file = Path.of(materials.findById(id).orElseThrow().getFileReference());
            assertEquals("A", Files.readString(file));
            service.delete(id);
            assertFalse(Files.exists(file));
            assertFalse(materials.existsById(id));
        } finally {
            admin.delete(courseId);
        }
    }

    @Test
    void uploadAndDeletionRollbackKeepDatabaseAndFilesConsistent() throws IOException {
        Long courseId = courses.save(new Course("Material rollback fixture", "")).getId();
        try {
            Long rolledBack = transactions.execute(status -> {
                Long id = upload(courseId);
                status.setRollbackOnly();
                return id;
            });
            assertFalse(materials.existsById(rolledBack));
            assertTrue(chunks.findByCourseId(courseId).isEmpty());
            assertDirectoryEmpty();

            Long id = upload(courseId);
            Path path = Path.of(materials.findById(id).orElseThrow().getFileReference());
            assertEquals(directory.toAbsolutePath().normalize(), path.getParent());
            assertEquals("Renamed", service.rename(id, " Renamed ").title());
            transactions.executeWithoutResult(status -> {
                service.delete(id);
                status.setRollbackOnly();
            });
            assertEquals("Loop instructions", Files.readString(path));
            assertEquals("Renamed", service.get(id).title());
            assertFalse(chunks.findByCourseId(courseId).isEmpty());
        } finally {
            admin.delete(courseId);
        }
        assertDirectoryEmpty();
    }

    @Test
    void materialDeletionPreservesHistoryAndCourseDeletionRemovesDependents() throws IOException {
        Long courseId = courses.save(new Course("Material cleanup fixture", "")).getId();
        Long second;
        Long sessionId;
        try {
            Long first = upload(courseId);
            second = upload(courseId);
            for (Long id : List.of(first, second)) {
                Progress row = new Progress();
                row.setCourseId(courseId);
                row.setMaterialId(id);
                row.setLearnerId(1L);
                progress.save(row);
            }
            byte[] hash = new byte[32];
            new SecureRandom().nextBytes(hash);
            sessionId = turns.save(new ChatRequest(courseId, "Question", null, null),
                    new Owner(hash, Instant.now().plusSeconds(3600)), "Question", "Saved answer", true,
                    List.of(new SourceReference(first, "Notes", 1), new SourceReference(second, "Notes", 1)))
                    .sessionId();
            Path original = Path.of(materials.findById(first).orElseThrow().getFileReference());
            service.delete(first);
            assertFalse(Files.exists(original));
            assertFalse(materials.existsById(first));
            assertTrue(progress.findByMaterialId(first).isEmpty());
            assertTrue(sources.findByMaterialId(first).isEmpty());
            assertEquals(1, sources.findByMaterialId(second).size());
            assertEquals(1, progress.findByMaterialId(second).size());
            assertEquals(List.of(second), chunks.findByCourseId(courseId).stream().map(c -> c.getMaterialId()).toList());
            assertEquals(List.of("Question", "Saved answer"), messages.findBySessionIdOrderByIdAsc(sessionId)
                    .stream().map(ChatMessage::getContent).toList());
        } finally {
            admin.delete(courseId);
        }
        assertFalse(courses.existsById(courseId));
        assertTrue(materials.findByCourseId(courseId).isEmpty());
        assertTrue(chunks.findByCourseId(courseId).isEmpty());
        assertTrue(progress.findByCourseId(courseId).isEmpty());
        assertTrue(sessions.findByCourseId(courseId).isEmpty());
        assertTrue(messages.findBySessionIdOrderByIdAsc(sessionId).isEmpty());
        assertTrue(sources.findByMaterialId(second).isEmpty());
        assertDirectoryEmpty();
    }

    private void assertDirectoryEmpty() throws IOException {
        try (var paths = Files.list(directory)) {
            assertEquals(0, paths.count());
        }
    }
}
