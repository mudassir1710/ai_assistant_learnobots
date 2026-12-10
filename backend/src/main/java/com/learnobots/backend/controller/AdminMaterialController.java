package com.learnobots.backend.controller;

import com.learnobots.backend.dto.MaterialView;
import com.learnobots.backend.service.MaterialService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@CrossOrigin(origins = "http://localhost:5173")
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

    @ExceptionHandler({IllegalArgumentException.class, MaxUploadSizeExceededException.class})
    public ResponseEntity<Map<String, String>> badRequest(Exception e) {
        String message = (e instanceof MaxUploadSizeExceededException)
                ? "The file is too large (maximum 10 MB)." : e.getMessage();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", message));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> notFound(NoSuchElementException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> serverProblem(IllegalStateException e) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "The file could not be stored."));
    }
}