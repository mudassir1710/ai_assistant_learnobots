package com.learnobots.backend.repository;

import com.learnobots.backend.entity.ChatSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ChatSessionRepository extends JpaRepository<ChatSession, Long> {
    @Query("select min(s.ownerExpiresAt) from ChatSession s " +
            "where s.ownerTokenHash = ?1 and s.ownerExpiresAt > ?2")
    Optional<Instant> findActiveOwnerExpiry(byte[] tokenHash, Instant now);

    List<ChatSession> findByLearnerIdAndOwnerTokenHashAndOwnerExpiresAtAfterOrderByIdDesc(
            Long learnerId, byte[] tokenHash, Instant now);

    List<ChatSession> findByLearnerId(Long learnerId);
    List<ChatSession> findByCourseId(Long courseId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ChatSession> findForUpdateById(Long id);
}
