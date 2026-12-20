package com.learnobots.backend.controller;

import com.learnobots.backend.dto.LearnerDashboard;
import com.learnobots.backend.dto.LearnerDashboard.Recommendation;
import com.learnobots.backend.service.RecommendationService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/learners/{learnerId}")
public class DashboardController {
    private final RecommendationService service;

    public DashboardController(RecommendationService service) {
        this.service = service;
    }

    @GetMapping("/recommendations")
    public ResponseEntity<List<Recommendation>> recommendations(@PathVariable("learnerId") Long learnerId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.recommendations(learnerId));
    }

    @GetMapping("/dashboard")
    public ResponseEntity<LearnerDashboard> dashboard(@PathVariable("learnerId") Long learnerId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.dashboard(learnerId));
    }
}
