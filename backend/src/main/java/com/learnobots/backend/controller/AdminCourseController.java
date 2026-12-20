package com.learnobots.backend.controller;

import com.learnobots.backend.entity.Course;
import com.learnobots.backend.service.CourseAdminService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/courses")
public class AdminCourseController {

    public record CourseInput(String title, String description) {}

    private final CourseAdminService service;

    public AdminCourseController(CourseAdminService service) {
        this.service = service;
    }

    @GetMapping
    public List<Course> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    public Course get(@PathVariable("id") Long id) {
        return service.get(id);
    }

    @PostMapping
    public ResponseEntity<Course> create(@RequestBody CourseInput in) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(in.title(), in.description()));
    }

    @PutMapping("/{id}")
    public Course update(@PathVariable("id") Long id, @RequestBody CourseInput in) {
        return service.update(id, in.title(), in.description());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
