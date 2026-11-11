
package com.learnobots.backend.repository;

import com.learnobots.backend.entity.Course;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseRepository
        extends JpaRepository<Course, Long> {

}
