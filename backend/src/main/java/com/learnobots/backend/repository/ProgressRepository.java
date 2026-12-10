package com.learnobots.backend.repository;

import com.learnobots.backend.entity.Progress;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ProgressRepository extends JpaRepository<Progress, Long> {
    List<Progress> findByLearnerId(Long learnerId);
    List<Progress> findByCourseId(Long courseId);
    List<Progress> findByMaterialId(Long materialId);
}
