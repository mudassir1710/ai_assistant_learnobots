package com.learnobots.backend;

import com.learnobots.backend.dto.ChatRequest;
import com.learnobots.backend.dto.LearnerOption;
import com.learnobots.backend.dto.SourceReference;
import com.learnobots.backend.entity.Course;
import com.learnobots.backend.entity.Progress;
import com.learnobots.backend.repository.*;
import com.learnobots.backend.security.ChatOwnership.Owner;
import com.learnobots.backend.service.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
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
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

// Separate transactions and fresh persistence contexts, exclusively in the opt-in sprint schema.
@SprintMysqlTest
class LearnerTransactionTests {
    @TempDir static Path directory;

    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry properties) {
        properties.add("materials.storage.dir", () -> directory.toString());
    }

    @Autowired TransactionTemplate transactions;
    @Autowired EntityManager manager;
    @Autowired LearnerService learners;
    @Autowired LearnerRepository learnerRows;
    @Autowired ProgressService tracking;
    @Autowired ProgressRepository progress;
    @Autowired MaterialService materials;
    @Autowired MaterialRepository documents;
    @Autowired MaterialChunkRepository chunks;
    @Autowired CourseRepository courses;
    @Autowired CourseAdminService admin;
    @Autowired ChatTurnPersistence turns;
    @Autowired ChatSessionRepository sessions;
    @Autowired ChatMessageRepository messages;
    @Autowired MessageSourceRepository sources;

    private Long course, material, first, second;
    private final String email = UUID.randomUUID() + "@example.test";

    @BeforeEach
    void createFixtures() {
        course = courses.save(new Course("Synthetic learner fixture", "")).getId();
        material = materials.upload(course, "Shared", new MockMultipartFile("file", "shared.txt",
                "text/plain", "Shared instructions".getBytes(StandardCharsets.UTF_8))).id();
        first = learners.create("Demo One", email).getId();
        second = learners.create("Demo Two", UUID.randomUUID() + "@example.test").getId();
    }

    @AfterEach
    void removeOnlyFixtures() {
        try {
            if (course != null && courses.existsById(course)) admin.delete(course);
        } finally {
            for (Long id : new Long[]{first, second}) {
                if (id != null && learnerRows.existsById(id)) learners.delete(id);
            }
        }
    }

    @Test
    void learnerDetailsAndUniqueProgressSurviveFreshReadsAndRolledBackEdits() {
        assertNotNull(learners.get(first).getCreatedAt());
        learners.update(first, "Revised", email.toUpperCase(java.util.Locale.ROOT));
        assertTrue(learners.options().contains(new LearnerOption(first, "Revised")));
        assertThrows(DuplicateLearnerEmailException.class, () -> learners.update(second, "Invalid", email));
        assertEquals("Demo Two", learners.get(second).getName());
        assertEquals("NOT_STARTED", tracking.list(first, course).getFirst().status());
        assertTrue(progress.findByLearnerId(first).isEmpty());
        var written = tracking.update(first, course, material, "IN_PROGRESS");
        assertNotNull(written.updatedAt());
        Long rowId = progress.findByLearnerId(first).getFirst().getId();
        tracking.update(first, course, material, "COMPLETED");
        assertEquals("COMPLETED", tracking.list(first, course).getFirst().status());
        assertEquals("NOT_STARTED", tracking.list(second, course).getFirst().status());
        transactions.executeWithoutResult(tx -> {
            tracking.update(first, course, material, "NOT_STARTED");
            assertEquals("NOT_STARTED", tracking.list(first, course).getFirst().status());
            tx.setRollbackOnly();
        });
        assertEquals("COMPLETED", tracking.list(first, course).getFirst().status());
        var duplicate = new Progress();
        duplicate.setLearnerId(first);
        duplicate.setMaterialId(material);
        duplicate.setCourseId(course);
        assertThrows(DataIntegrityViolationException.class, () -> progress.saveAndFlush(duplicate));
        assertEquals(List.of(rowId), progress.findByLearnerId(first).stream().map(Progress::getId).toList());
    }

    @Test
    void concurrentFirstUpdatesLeaveOneRow() throws Exception {
        var ready = new CountDownLatch(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var writes = List.of("IN_PROGRESS", "COMPLETED").stream().map(status -> pool.submit(() -> {
                ready.countDown();
                assertTrue(ready.await(10, TimeUnit.SECONDS));
                return tracking.update(first, course, material, status);
            })).toList();
            for (var write : writes) assertNotNull(write.get(30, TimeUnit.SECONDS).updatedAt());
        }
        var rows = progress.findByLearnerId(first);
        assertEquals(1, rows.size());
        assertTrue(List.of("IN_PROGRESS", "COMPLETED").contains(rows.getFirst().getStatus()));
    }

    private Long chat(Long learner) {
        byte[] digest = new byte[32];
        new SecureRandom().nextBytes(digest);
        return turns.save(new ChatRequest(course, "Question", null, learner),
                new Owner(digest, Instant.now().plusSeconds(3600)), "Question", "Answer", true,
                List.of(new SourceReference(material, "Shared", 1))).sessionId();
    }

    private void assertIntact(Long sessionId) {
        assertTrue(sessions.existsById(sessionId));
        var history = messages.findBySessionIdOrderByIdAsc(sessionId);
        assertEquals(2, history.size());
        var citations = sources.findByMessageId(history.getLast().getId());
        assertEquals(1, citations.size());
        assertEquals(material, citations.getFirst().getMaterialId());
    }

    @Test
    void deletionRollsBackTogetherThenCommitsOnlyTheTargetDependents() throws IOException {
        var path = Path.of(documents.findById(material).orElseThrow().getFileReference());
        assertEquals(directory.toAbsolutePath().normalize(), path.getParent());
        tracking.update(first, course, material, "IN_PROGRESS");
        tracking.update(second, course, material, "COMPLETED");
        var mine = List.of(chat(first), chat(first));
        var other = chat(second);
        var anonymous = chat(null);
        var replies = mine.stream().map(id -> messages.findBySessionIdOrderByIdAsc(id).getLast().getId()).toList();

        transactions.executeWithoutResult(tx -> {
            learners.delete(first);
            manager.flush();
            manager.clear();
            assertFalse(learnerRows.existsById(first));
            assertTrue(sessions.findByLearnerId(first).isEmpty());
            assertTrue(progress.findByLearnerId(first).isEmpty());
            for (Long id : replies) assertTrue(sources.findByMessageId(id).isEmpty());
            tx.setRollbackOnly();
        });
        assertEquals("IN_PROGRESS", tracking.list(first, course).getFirst().status());
        mine.forEach(this::assertIntact);
        learners.delete(first);
        assertFalse(learnerRows.existsById(first));
        assertTrue(progress.findByLearnerId(first).isEmpty());
        assertTrue(sessions.findByLearnerId(first).isEmpty());
        for (Long id : mine) assertTrue(messages.findBySessionIdOrderByIdAsc(id).isEmpty());
        for (Long id : replies) assertTrue(sources.findByMessageId(id).isEmpty());
        assertThrows(NoSuchElementException.class, () -> chat(first));
        assertThrows(NoSuchElementException.class, () -> tracking.update(first, course, material, "COMPLETED"));
        assertEquals("COMPLETED", tracking.list(second, course).getFirst().status());
        assertIntact(other);
        assertIntact(anonymous);
        assertNull(sessions.findById(anonymous).orElseThrow().getLearnerId());
        assertTrue(courses.existsById(course));
        assertTrue(documents.existsById(material));
        assertFalse(chunks.findByCourseId(course).isEmpty());
        assertEquals("Shared instructions", Files.readString(path));
    }
}
