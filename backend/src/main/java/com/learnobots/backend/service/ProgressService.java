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
        if (!learners.existsById(learnerId) || (courseId != null && !courses.existsById(courseId))) {
            throw new NoSuchElementException();
        }
        var rows = courseId == null ? progress.findByLearnerId(learnerId)
                : progress.findByLearnerIdAndCourseId(learnerId, courseId);
        var saved = rows.stream()
                .collect(Collectors.toMap(Progress::getMaterialId, Function.identity()));
        // Start with the course catalog. Unvisited materials need no database writes.
        var catalog = courseId == null ? materials.findAll() : materials.findByCourseId(courseId);
        return catalog.stream().map(material -> {
            var row = saved.get(material.getId());
            return row != null && material.getCourseId().equals(row.getCourseId()) ? view(row)
                    : new ProgressView(learnerId, material.getCourseId(), material.getId(), "NOT_STARTED", null);
        }).toList();
    }

    @Transactional
    public ProgressView update(Long learnerId, Long courseId, Long materialId, String status) {
        if (status == null || !STATES.contains(status)) {
            throw new RequestValidationException("Choose NOT_STARTED, IN_PROGRESS or COMPLETED.");
        }
        // The shorter SRS route omits the course. Resolve it before taking the usual ordered locks.
        Long parent = courseId != null ? courseId : materials.findById(materialId)
                .orElseThrow(NoSuchElementException::new).getCourseId();
        // Lock parents in chat order. The exclusive learner lock also serializes concurrent first writes.
        courses.findForShareById(parent).orElseThrow(NoSuchElementException::new);
        learners.findForUpdateById(learnerId).orElseThrow(NoSuchElementException::new);
        materials.findForProgressById(materialId).filter(m -> parent.equals(m.getCourseId()))
                .orElseThrow(NoSuchElementException::new);
        var row = progress.findByLearnerIdAndMaterialId(learnerId, materialId).orElseGet(() -> {
            Progress created = new Progress();
            created.setLearnerId(learnerId);
            created.setCourseId(parent);
            created.setMaterialId(materialId);
            return created;
        });
        if (!parent.equals(row.getCourseId())) {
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
