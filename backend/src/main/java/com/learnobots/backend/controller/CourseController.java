
package com.learnobots.backend.controller;

import com.learnobots.backend.entity.Course;
import com.learnobots.backend.repository.CourseRepository;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/courses")
@CrossOrigin(origins = "http://localhost:5173")
public class CourseController {

    private final CourseRepository courseRepository;

    public CourseController(CourseRepository courseRepository) {
        this.courseRepository = courseRepository;
    }

    @GetMapping
    public List<Course> getAllCourses() {
        return courseRepository.findAll();
    }

@PostMapping
public Course createCourse(@RequestBody Course course) {
    return courseRepository.save(course);
}

}
