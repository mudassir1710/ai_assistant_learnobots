package com.learnobots.backend.controller;

import com.learnobots.backend.entity.Course;
import com.learnobots.backend.service.CourseAdminService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@CrossOrigin(origins = "http://localhost:5173")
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

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> notFound(NoSuchElementException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
    }
}