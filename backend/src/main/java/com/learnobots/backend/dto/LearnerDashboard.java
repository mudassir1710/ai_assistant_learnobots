package com.learnobots.backend.dto;

import java.util.List;

public record LearnerDashboard(Long learnerId, int availableCourses, Counts overall,
                               List<CourseProgress> courses, List<Recommendation> recommendations) {
    public record CourseProgress(Long courseId, String courseTitle, Counts progress) {}

    public record Counts(int totalMaterials, int completed, int inProgress, int notStarted,
                         Double completionPercent) {
        public static Counts of(int total, int completed, int inProgress) {
            Double percent = total == 0 ? null : Math.round(10000.0 * completed / total) / 100.0;
            return new Counts(total, completed, inProgress, total - completed - inProgress, percent);
        }
    }

    public record Recommendation(Long materialId, String materialTitle, Long courseId, String courseTitle) {}
}
