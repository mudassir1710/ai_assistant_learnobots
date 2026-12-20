package com.learnobots.backend.controller;

import com.learnobots.backend.dto.MaterialView;
import com.learnobots.backend.service.MaterialService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Public, read-only list of the materials of a course. Students see it on the empty chat screen.
// It returns titles, types, sizes and page counts only, never the stored file path.
@RestController
@RequestMapping("/api/courses")
public class CourseMaterialController {

    private final MaterialService service;

    public CourseMaterialController(MaterialService service) {
        this.service = service;
    }

    @GetMapping("/{courseId}/materials")
    public List<MaterialView> list(@PathVariable("courseId") Long courseId) {
        return service.list(courseId);
    }
}
