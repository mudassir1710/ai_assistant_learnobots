package com.learnobots.backend.controller;

import com.learnobots.backend.entity.Learner;
import com.learnobots.backend.service.LearnerService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/learners")
public class AdminLearnerController {
    public record LearnerInput(String name, String email) {}

    private final LearnerService service;

    public AdminLearnerController(LearnerService service) {
        this.service = service;
    }

    @GetMapping
    public List<Learner> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    public Learner get(@PathVariable("id") Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Learner create(@RequestBody LearnerInput input) {
        return service.create(input.name(), input.email());
    }

    @PutMapping("/{id}")
    public Learner update(@PathVariable("id") Long id, @RequestBody LearnerInput input) {
        return service.update(id, input.name(), input.email());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") Long id) {
        service.delete(id);
    }
}
