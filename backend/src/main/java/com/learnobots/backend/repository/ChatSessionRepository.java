package com.learnobots.backend.repository;

import com.learnobots.backend.entity.ChatSession;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ChatSessionRepository extends JpaRepository<ChatSession, Long> {
    List<ChatSession> findByLearnerIdOrderByIdDesc(Long learnerId);
        List<ChatSession> findByCourseId(Long courseId);
};
