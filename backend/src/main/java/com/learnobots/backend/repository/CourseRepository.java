
package com.learnobots.backend.repository;

import com.learnobots.backend.entity.Course;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface CourseRepository
        extends JpaRepository<Course, Long> {

    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<Course> findForShareById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Course> findForDeletionById(Long id);
}
