package com.learnobots.backend.service;

import com.learnobots.backend.dto.LearnerDashboard.Counts;
import com.learnobots.backend.dto.LearnerDashboard.Recommendation;
import com.learnobots.backend.dto.StudyRow;
import com.learnobots.backend.repository.CourseRepository;
import com.learnobots.backend.repository.LearnerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RecommendationServiceTest {
    private final LearnerRepository learners = mock(LearnerRepository.class);
    private final CourseRepository courses = mock(CourseRepository.class);
    private final RecommendationService service = new RecommendationService(learners, courses);

    @BeforeEach
    void setup() {
        when(learners.existsById(7L)).thenReturn(true);
    }

    private StudyRow row(long course, long material, String status) {
        return new StudyRow(course, "Course " + course, material, "Notes " + material, status);
    }

    @Test
    void lowestAbsoluteCountWinsEvenWhenItsCompletionPercentageIsHigher() {
        when(courses.findStudyRows(7L)).thenReturn(List.of(
                row(1, 1, "COMPLETED"), row(1, 2, "COMPLETED"), row(1, 3, null),
                row(1, 4, null), row(1, 5, null),
                row(2, 6, "COMPLETED"), row(2, 7, "IN_PROGRESS")));
        var result = service.dashboard(7L);
        assertEquals(2, result.availableCourses());
        assertEquals(new Counts(5, 2, 0, 3, 40.0), result.courses().getFirst().progress());
        assertEquals(new Counts(2, 1, 1, 0, 50.0), result.courses().getLast().progress());
        assertEquals(new Counts(7, 3, 1, 3, 42.86), result.overall());
        assertEquals(List.of(new Recommendation(7L, "Notes 7", 2L, "Course 2")), result.recommendations());
        verify(courses, only()).findStudyRows(7L);
    }

    @Test
    void tiesPreferSmallerCourseIdAndOnlyThreeIncompleteItemsFromIt() {
        when(courses.findStudyRows(7L)).thenReturn(List.of(
                row(9, 1, "COMPLETED"), row(9, 2, null),
                row(3, 5, null), row(3, 6, "COMPLETED"), row(3, 7, "IN_PROGRESS"),
                row(3, 11, "NOT_STARTED"), row(3, 13, null)));
        assertEquals(List.of(new Recommendation(5L, "Notes 5", 3L, "Course 3"),
                new Recommendation(7L, "Notes 7", 3L, "Course 3"),
                new Recommendation(11L, "Notes 11", 3L, "Course 3")), service.recommendations(7L));
    }

    @Test
    void emptyAndFinishedCoursesStayVisibleButNeverWin() {
        when(courses.findStudyRows(7L)).thenReturn(List.of(
                new StudyRow(1L, "Empty", null, null, null), row(2, 4, "COMPLETED"),
                row(3, 8, "COMPLETED"), row(3, 9, null)));
        var result = service.dashboard(7L);
        assertEquals(3, result.availableCourses());
        assertEquals(new Counts(0, 0, 0, 0, null), result.courses().getFirst().progress());
        assertEquals(100.0, result.courses().get(1).progress().completionPercent());
        assertEquals(new Counts(3, 2, 0, 1, 66.67), result.overall());
        assertEquals(List.of(new Recommendation(9L, "Notes 9", 3L, "Course 3")), result.recommendations());
    }

    @Test
    void freshReadsReflectProgressChangesAndRemovedMaterials() {
        when(courses.findStudyRows(7L))
                .thenReturn(List.of(row(1, 1, null), row(1, 2, "IN_PROGRESS")))
                .thenReturn(List.of(row(1, 1, "COMPLETED"), row(1, 2, "IN_PROGRESS")))
                .thenReturn(List.of(row(1, 1, "COMPLETED")));
        assertEquals(new Counts(2, 0, 1, 1, 0.0), service.dashboard(7L).overall());
        assertEquals(List.of(new Recommendation(2L, "Notes 2", 1L, "Course 1")), service.recommendations(7L));
        var result = service.dashboard(7L);
        assertEquals(new Counts(1, 1, 0, 0, 100.0), result.overall());
        assertTrue(result.recommendations().isEmpty());
    }

    @Test
    void emptyCatalogHasNoPercentageOrRecommendations() {
        var result = service.dashboard(7L);
        assertEquals(0, result.availableCourses());
        assertNull(result.overall().completionPercent());
        assertTrue(result.recommendations().isEmpty());
    }

    @Test
    void oneLearnersCompletionDoesNotAffectAnother() {
        when(learners.existsById(8L)).thenReturn(true);
        when(courses.findStudyRows(7L)).thenReturn(List.of(row(1, 2, "COMPLETED")));
        when(courses.findStudyRows(8L)).thenReturn(List.of(row(1, 2, null)));
        assertTrue(service.recommendations(7L).isEmpty());
        assertEquals(1, service.dashboard(8L).overall().notStarted());
        assertEquals(2L, service.recommendations(8L).getFirst().materialId());
        assertTrue(service.recommendations(7L).isEmpty());
    }

    @Test
    void unknownLearnerCannotReadTheCatalogThroughEitherMethod() {
        assertThrows(NoSuchElementException.class, () -> service.dashboard(99L));
        assertThrows(NoSuchElementException.class, () -> service.recommendations(99L));
        verifyNoInteractions(courses);
    }
}
