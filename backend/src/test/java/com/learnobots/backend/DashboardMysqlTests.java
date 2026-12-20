package com.learnobots.backend;

import com.learnobots.backend.dto.LearnerDashboard;
import com.learnobots.backend.dto.LearnerDashboard.Counts;
import com.learnobots.backend.dto.LearnerDashboard.Recommendation;
import com.learnobots.backend.entity.Course;
import com.learnobots.backend.entity.Material;
import com.learnobots.backend.repository.CourseRepository;
import com.learnobots.backend.repository.MaterialRepository;
import com.learnobots.backend.service.LearnerService;
import com.learnobots.backend.service.ProgressService;
import com.learnobots.backend.service.RecommendationService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SprintMysqlTest
@Transactional
class DashboardMysqlTests {
    @Autowired EntityManager manager;
    @Autowired CourseRepository courses;
    @Autowired MaterialRepository materials;
    @Autowired LearnerService learners;
    @Autowired ProgressService progress;
    @Autowired RecommendationService service;

    private Long learner() {
        return learners.create("Synthetic dashboard learner", UUID.randomUUID() + "@example.test").getId();
    }

    private Long material(Long course, String title) {
        var row = new Material();
        row.setCourseId(course);
        row.setTitle(title);
        row.setFileType("txt");
        row.setPageCount(1);
        return materials.save(row).getId();
    }

    private LearnerDashboard read(Long id) {
        manager.flush();
        manager.clear();
        return service.dashboard(id);
    }

    private Counts course(LearnerDashboard dashboard, Long id) {
        return dashboard.courses().stream().filter(row -> row.courseId().equals(id))
                .findFirst().orElseThrow().progress();
    }

    @Test
    void projectedCountsAndRecommendationsFollowStoredProgressAndMaterialOrder() {
        Long id = learner();
        // All fixture rows roll back. Neutralize any existing sprint catalog for this new learner only.
        for (var row : courses.findStudyRows(id)) {
            if (row.materialId() != null) progress.update(id, row.courseId(), row.materialId(), "COMPLETED");
        }
        int baseline = read(id).overall().totalMaterials();
        Long empty = courses.save(new Course("Empty", "")).getId();
        Long first = courses.save(new Course("First", "")).getId();
        Long second = courses.save(new Course("Second", "")).getId();
        Long a = material(first, "Z");
        Long b = material(first, "Y");
        Long c = material(first, "X");
        Long d = material(first, "W");
        Long e = material(second, "A");
        progress.update(id, null, b, "IN_PROGRESS");
        assertTrue(progress.list(id, null).stream().anyMatch(row -> row.materialId().equals(b)
                && row.courseId().equals(first) && row.status().equals("IN_PROGRESS")));
        var initial = read(id);
        assertNull(course(initial, empty).completionPercent());
        assertEquals(new Counts(4, 0, 1, 3, 0.0), course(initial, first));
        assertEquals(List.of(a, b, c), initial.recommendations().stream().map(Recommendation::materialId).toList());
        progress.update(id, first, a, "COMPLETED");
        var changed = read(id);
        assertEquals(new Counts(4, 1, 1, 2, 25.0), course(changed, first));
        assertEquals(baseline + 5, changed.overall().totalMaterials());
        assertEquals(baseline + 1, changed.overall().completed());
        assertEquals(100.0 * (baseline + 1) / (baseline + 5), changed.overall().completionPercent(), 0.0051);
        assertEquals(List.of(new Recommendation(e, "A", second, "Second")), service.recommendations(id));
        progress.update(id, second, e, "COMPLETED");
        for (Long item : List.of(b, c, d)) progress.update(id, first, item, "COMPLETED");
        assertTrue(read(id).recommendations().isEmpty());
        assertEquals(100.0, read(id).overall().completionPercent());
    }

    @Test
    void anotherLearnersProgressDoesNotCreateOrDuplicateJoinedRows() {
        Long a = learner(), b = learner(), missing = learner();
        Long course = courses.save(new Course("Synthetic", "")).getId();
        Long item = material(course, "Shared");
        progress.update(a, course, item, "COMPLETED");
        progress.update(b, course, item, "IN_PROGRESS");
        assertEquals(new Counts(1, 1, 0, 0, 100.0), course(read(a), course));
        assertEquals(new Counts(1, 0, 1, 0, 0.0), course(read(b), course));
        assertEquals(new Counts(1, 0, 0, 1, 0.0), course(read(missing), course));
    }
}
