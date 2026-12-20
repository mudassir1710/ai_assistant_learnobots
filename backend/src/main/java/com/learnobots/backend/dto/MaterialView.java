package com.learnobots.backend.dto;

import com.learnobots.backend.entity.Material;
import java.time.LocalDateTime;

public record MaterialView(Long id, Long courseId, String title, String fileType,
                           Long fileSize, Integer pageCount, LocalDateTime uploadedAt, boolean indexingFailed) {

    public static MaterialView from(Material m) {
        return new MaterialView(m.getId(), m.getCourseId(), m.getTitle(), m.getFileType(),
                m.getFileSize(), m.getPageCount(), m.getUploadedAt(), m.isIndexingFailed());
    }
}
