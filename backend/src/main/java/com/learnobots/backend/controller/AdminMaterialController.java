package com.learnobots.backend.controller;

import com.learnobots.backend.dto.MaterialView;
import com.learnobots.backend.service.MaterialService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminMaterialController {

    public record TitleInput(String title) {}

    private final MaterialService service;

    public AdminMaterialController(MaterialService service) {
        this.service = service;
    }

    @PostMapping("/courses/{courseId}/materials")
    public ResponseEntity<MaterialView> upload(
            @PathVariable("courseId") Long courseId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "title", required = false) String title) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.upload(courseId, title, file));
    }

    @GetMapping("/courses/{courseId}/materials")
    public List<MaterialView> list(@PathVariable("courseId") Long courseId) {
        return service.list(courseId);
    }

    @GetMapping("/materials/{id}")
    public MaterialView get(@PathVariable("id") Long id) {
        return service.get(id);
    }

    @PutMapping("/materials/{id}")
    public MaterialView rename(@PathVariable("id") Long id, @RequestBody TitleInput in) {
        return service.rename(id, in.title());
    }

    @DeleteMapping("/materials/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
