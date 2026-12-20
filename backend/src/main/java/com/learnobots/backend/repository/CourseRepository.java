
package com.learnobots.backend.repository;

import com.learnobots.backend.dto.StudyRow;
import com.learnobots.backend.entity.Course;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CourseRepository
        extends JpaRepository<Course, Long> {

    // Keep the learner predicate in the join so missing progress and empty courses remain visible.
    @Query("""
            select new com.learnobots.backend.dto.StudyRow(c.id, c.title, m.id, m.title, p.status)
            from Course c
            left join Material m on m.courseId = c.id
            left join Progress p on p.materialId = m.id and p.courseId = c.id and p.learnerId = ?1
            order by c.id, m.id
            """)
    List<StudyRow> findStudyRows(Long learnerId);

    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<Course> findForShareById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Course> findForDeletionById(Long id);
}
