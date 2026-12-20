package com.learnobots.backend.repository;

import com.learnobots.backend.entity.Progress;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

public interface ProgressRepository extends JpaRepository<Progress, Long> {
    List<Progress> findByLearnerIdAndCourseId(Long learnerId, Long courseId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Progress> findByLearnerIdAndMaterialId(Long learnerId, Long materialId);

    List<Progress> findByLearnerId(Long learnerId);
    List<Progress> findByCourseId(Long courseId);
    List<Progress> findByMaterialId(Long materialId);
}
