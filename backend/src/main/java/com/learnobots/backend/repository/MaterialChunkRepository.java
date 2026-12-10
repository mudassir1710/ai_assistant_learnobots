package com.learnobots.backend.repository;

import com.learnobots.backend.entity.MaterialChunk;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MaterialChunkRepository extends JpaRepository<MaterialChunk, Long> {
    List<MaterialChunk> findByCourseId(Long courseId);
    void deleteByMaterialId(Long materialId);
}