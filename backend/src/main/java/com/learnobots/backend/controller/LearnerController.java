package com.learnobots.backend.controller;

import com.learnobots.backend.dto.LearnerOption;
import com.learnobots.backend.service.LearnerService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/learners")
public class LearnerController {
    private final LearnerService service;

    public LearnerController(LearnerService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<LearnerOption>> options() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.options());
    }
}
