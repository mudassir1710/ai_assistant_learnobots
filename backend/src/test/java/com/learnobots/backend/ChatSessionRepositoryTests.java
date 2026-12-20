package com.learnobots.backend;

import com.learnobots.backend.entity.ChatSession;
import com.learnobots.backend.repository.ChatSessionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Run only in the dedicated schema. The transaction rolls back all synthetic rows.
@SprintMysqlTest
@Transactional
class ChatSessionRepositoryTests {
    @Autowired ChatSessionRepository sessions;
    @Autowired EntityManager entityManager;

    @Test
    void ownershipAndHistoryFiltersSurviveMysqlRoundTrip() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant deadline = now.plusSeconds(3600);
        SecureRandom random = new SecureRandom();
        byte[] a = new byte[32];
        byte[] b = new byte[32];
        random.nextBytes(a);
        random.nextBytes(b);
        Long first = insert(9L, a, deadline);
        insert(null, a, deadline);
        insert(8L, a, deadline);
        insert(9L, a, now);
        insert(9L, b, deadline);
        Long legacy = insert(9L, null, null);
        Long latest = insert(9L, a, deadline);
        entityManager.flush();
        entityManager.clear();

        assertNull(sessions.findById(legacy).orElseThrow().getOwnerTokenHash());
        assertArrayEquals(a, sessions.findById(first).orElseThrow().getOwnerTokenHash());
        assertEquals(deadline, sessions.findActiveOwnerExpiry(a, now).orElseThrow());
        assertTrue(sessions.findActiveOwnerExpiry(a, deadline).isEmpty());
        assertEquals(List.of(latest, first), sessions
                .findByLearnerIdAndOwnerTokenHashAndOwnerExpiresAtAfterOrderByIdDesc(9L, a, now)
                .stream().map(ChatSession::getId).toList());
    }

    private Long insert(Long learner, byte[] digest, Instant expiry) {
        var session = new ChatSession();
        session.setCourseId(1L);
        session.setLearnerId(learner);
        session.setOwnership(digest, expiry);
        return sessions.save(session).getId();
    }
}
