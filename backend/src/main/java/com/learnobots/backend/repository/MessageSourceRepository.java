package com.learnobots.backend.repository;

import com.learnobots.backend.entity.MessageSource;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MessageSourceRepository extends JpaRepository<MessageSource, Long> {
    List<MessageSource> findByMessageId(Long messageId);
    List<MessageSource> findByMaterialId(Long materialId);
}