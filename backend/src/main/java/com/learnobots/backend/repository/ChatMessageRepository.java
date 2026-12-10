package com.learnobots.backend.repository;

import com.learnobots.backend.entity.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    List<ChatMessage> findBySessionIdOrderByIdAsc(Long sessionId);
    List<ChatMessage> findTop6BySessionIdOrderByIdDesc(Long sessionId);
}