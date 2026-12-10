package com.learnobots.backend.service;

import com.learnobots.backend.entity.ChatMessage;
import com.learnobots.backend.entity.ChatSession;
import com.learnobots.backend.entity.Course;
import com.learnobots.backend.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;

@Service
public class CourseAdminService {

    private final CourseRepository courseRepository;
    private final MaterialRepository materialRepository;
    private final ProgressRepository progressRepository;
    private final ChatSessionRepository sessionRepository;
    private final ChatMessageRepository messageRepository;
    private final MessageSourceRepository sourceRepository;

    public CourseAdminService(CourseRepository courseRepository,
                              MaterialRepository materialRepository,
                              ProgressRepository progressRepository,
                              ChatSessionRepository sessionRepository,
                              ChatMessageRepository messageRepository,
                              MessageSourceRepository sourceRepository) {
        this.courseRepository = courseRepository;
        this.materialRepository = materialRepository;
        this.progressRepository = progressRepository;
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.sourceRepository = sourceRepository;
    }

    public List<Course> list() {
        return courseRepository.findAll();
    }

    public Course get(Long id) {
        return courseRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Course not found."));
    }

    public Course create(String title, String description) {
        Course c = new Course();
        apply(c, title, description);
        return courseRepository.save(c);
    }

    public Course update(Long id, String title, String description) {
        Course c = get(id);
        apply(c, title, description);
        return courseRepository.save(c);
    }

    // FR-36: deleting a course also deletes everything that belongs to it.
    @Transactional
    public void delete(Long id) {
        if (!courseRepository.existsById(id)) {
            throw new NoSuchElementException("Course not found.");
        }
        for (ChatSession s : sessionRepository.findByCourseId(id)) {
            for (ChatMessage m : messageRepository.findBySessionIdOrderByIdAsc(s.getId())) {
                sourceRepository.deleteAll(sourceRepository.findByMessageId(m.getId()));
                messageRepository.delete(m);
            }
            sessionRepository.delete(s);
        }
        progressRepository.deleteAll(progressRepository.findByCourseId(id));
        materialRepository.deleteAll(materialRepository.findByCourseId(id));
        courseRepository.deleteById(id);
    }

    private void apply(Course c, String title, String description) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Title must not be empty.");
        }
        if (title.trim().length() > 255
                || (description != null && description.length() > 255)) {
            throw new IllegalArgumentException("Title and description must be at most 255 characters.");
        }
        c.setTitle(title.trim());
        c.setDescription(description == null ? "" : description.trim());
    }
}