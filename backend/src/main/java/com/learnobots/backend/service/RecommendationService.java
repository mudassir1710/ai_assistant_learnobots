package com.learnobots.backend.service;

import com.learnobots.backend.dto.LearnerDashboard;
import com.learnobots.backend.dto.LearnerDashboard.Counts;
import com.learnobots.backend.dto.LearnerDashboard.CourseProgress;
import com.learnobots.backend.dto.LearnerDashboard.Recommendation;
import com.learnobots.backend.dto.StudyRow;
import com.learnobots.backend.repository.CourseRepository;
import com.learnobots.backend.repository.LearnerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@Transactional(readOnly = true)
public class RecommendationService {
    private static final int LIMIT = 3;
    private final LearnerRepository learners;
    private final CourseRepository courses;

    public RecommendationService(LearnerRepository learners, CourseRepository courses) {
        this.learners = learners;
        this.courses = courses;
    }

    public List<Recommendation> recommendations(Long learnerId) {
        return dashboard(learnerId).recommendations();
    }

    public LearnerDashboard dashboard(Long learnerId) {
        if (learnerId == null || !learners.existsById(learnerId)) throw new NoSuchElementException();

        // The query orders courses and materials by ID. Retain only the first three candidates per course.
        Map<Long, CourseTotals> catalog = new LinkedHashMap<>();
        for (StudyRow row : courses.findStudyRows(learnerId)) {
            catalog.computeIfAbsent(row.courseId(), id -> new CourseTotals(row.courseTitle())).add(row);
        }

        List<CourseProgress> results = new ArrayList<>();
        int total = 0, completed = 0, inProgress = 0;
        for (var entry : catalog.entrySet()) {
            var course = entry.getValue();
            results.add(new CourseProgress(entry.getKey(), course.title,
                    Counts.of(course.total, course.completed, course.inProgress)));
            total += course.total;
            completed += course.completed;
            inProgress += course.inProgress;
        }

        // FR-45 compares absolute completed counts. Empty and fully completed courses have no candidates.
        var picks = results.stream()
                .filter(c -> c.progress().completed() < c.progress().totalMaterials())
                .min(Comparator.comparingInt((CourseProgress c) -> c.progress().completed())
                        .thenComparing(CourseProgress::courseId))
                .map(c -> List.copyOf(catalog.get(c.courseId()).candidates))
                .orElse(List.of());
        return new LearnerDashboard(learnerId, results.size(), Counts.of(total, completed, inProgress),
                List.copyOf(results), picks);
    }

    private static final class CourseTotals {
        final String title;
        final List<Recommendation> candidates = new ArrayList<>(LIMIT);
        int total, completed, inProgress;

        CourseTotals(String title) {
            this.title = title;
        }

        void add(StudyRow row) {
            if (row.materialId() == null) return;
            total++;
            if ("COMPLETED".equals(row.status())) {
                completed++;
                return;
            }
            if ("IN_PROGRESS".equals(row.status())) inProgress++;
            if (candidates.size() < LIMIT) {
                candidates.add(new Recommendation(row.materialId(), row.materialTitle(), row.courseId(), title));
            }
        }
    }
}
