package com.learnobots.backend.controller;

import com.learnobots.backend.dto.ProgressView;
import com.learnobots.backend.service.ProgressService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Public synthetic progress is selected by ID. It grants no access to chat history or admin data.
@RestController
@RequestMapping("/api/learners/{learnerId}/courses/{courseId}/progress")
public class ProgressController {
    public record StatusInput(String status) {}
    private final ProgressService service;

    public ProgressController(ProgressService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<ProgressView>> list(@PathVariable("learnerId") Long learnerId,
                                                    @PathVariable("courseId") Long courseId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.list(learnerId, courseId));
    }

    @PutMapping(value = "/{materialId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ProgressView> update(@PathVariable("learnerId") Long learnerId,
                                               @PathVariable("courseId") Long courseId,
                                               @PathVariable("materialId") Long materialId,
                                               @RequestBody StatusInput input) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.update(learnerId, courseId, materialId, input.status()));
    }
}
