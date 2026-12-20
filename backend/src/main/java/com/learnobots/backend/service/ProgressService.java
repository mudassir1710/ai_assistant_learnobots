package com.learnobots.backend.service;

import com.learnobots.backend.dto.ProgressView;
import com.learnobots.backend.entity.Progress;
import com.learnobots.backend.repository.CourseRepository;
import com.learnobots.backend.repository.LearnerRepository;
import com.learnobots.backend.repository.MaterialRepository;
import com.learnobots.backend.repository.ProgressRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProgressService {
    private static final Set<String> STATES = Set.of("NOT_STARTED", "IN_PROGRESS", "COMPLETED");
    private final LearnerRepository learners;
    private final CourseRepository courses;
    private final MaterialRepository materials;
    private final ProgressRepository progress;

    public ProgressService(LearnerRepository learners, CourseRepository courses,
                           MaterialRepository materials, ProgressRepository progress) {
        this.learners = learners;
        this.courses = courses;
        this.materials = materials;
        this.progress = progress;
    }

    @Transactional(readOnly = true)
    public List<ProgressView> list(Long learnerId, Long courseId) {
        if (!learners.existsById(learnerId) || !courses.existsById(courseId)) {
            throw new NoSuchElementException();
        }
        var saved = progress.findByLearnerIdAndCourseId(learnerId, courseId).stream()
                .collect(Collectors.toMap(Progress::getMaterialId, Function.identity()));
        // Start with the course catalog. Unvisited materials need no database writes.
        return materials.findByCourseId(courseId).stream().map(material -> {
            var row = saved.get(material.getId());
            return row == null ? new ProgressView(learnerId, courseId, material.getId(), "NOT_STARTED", null)
                    : view(row);
        }).toList();
    }

    @Transactional
    public ProgressView update(Long learnerId, Long courseId, Long materialId, String status) {
        if (status == null || !STATES.contains(status)) {
            throw new RequestValidationException("Choose NOT_STARTED, IN_PROGRESS or COMPLETED.");
        }
        // Lock parents in chat order. The exclusive learner lock also serializes concurrent first writes.
        courses.findForShareById(courseId).orElseThrow(NoSuchElementException::new);
        learners.findForUpdateById(learnerId).orElseThrow(NoSuchElementException::new);
        materials.findForProgressById(materialId).filter(m -> courseId.equals(m.getCourseId()))
                .orElseThrow(NoSuchElementException::new);
        var row = progress.findByLearnerIdAndMaterialId(learnerId, materialId).orElseGet(() -> {
            Progress created = new Progress();
            created.setLearnerId(learnerId);
            created.setCourseId(courseId);
            created.setMaterialId(materialId);
            return created;
        });
        if (!courseId.equals(row.getCourseId())) {
            throw new RequestValidationException("Existing progress does not match this course.");
        }
        row.setStatus(status);
        // Flush before returning the timestamp assigned by the entity lifecycle callback.
        return view(progress.saveAndFlush(row));
    }

    private static ProgressView view(Progress row) {
        return new ProgressView(row.getLearnerId(), row.getCourseId(), row.getMaterialId(),
                row.getStatus(), row.getUpdatedAt());
    }
}
