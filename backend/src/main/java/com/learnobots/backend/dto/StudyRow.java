package com.learnobots.backend.dto;

// Internal projection. A null material represents an empty course, a null status an unvisited material.
public record StudyRow(Long courseId, String courseTitle, Long materialId, String materialTitle, String status) {}
