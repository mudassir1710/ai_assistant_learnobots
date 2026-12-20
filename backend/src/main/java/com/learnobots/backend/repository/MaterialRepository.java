package com.learnobots.backend.repository;

import com.learnobots.backend.entity.Material;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.List;
import java.util.Optional;

public interface MaterialRepository extends JpaRepository<Material, Long> {
    List<Material> findByCourseId(Long courseId);

    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<Material> findForProgressById(Long id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<Material> findForChatById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Material> findForUpdateById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Material> findForDeletionByCourseId(Long courseId);
}
