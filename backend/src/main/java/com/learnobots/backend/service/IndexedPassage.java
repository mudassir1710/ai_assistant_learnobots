package com.learnobots.backend.service;

import com.learnobots.backend.entity.Material;
import com.learnobots.backend.entity.MaterialChunk;
import com.learnobots.backend.repository.MaterialChunkRepository;
import com.learnobots.backend.repository.MaterialRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

// Validate both sides of the scalar material ID before ranking or sending content to the model.
record IndexedPassage(MaterialChunk chunk, RetrievedPassage passage) {
    static List<IndexedPassage> load(Long courseId, MaterialChunkRepository chunks, MaterialRepository materials) {
        var rows = chunks.findByCourseId(courseId).stream()
                .filter(c -> courseId.equals(c.getCourseId()) && c.getMaterialId() != null && c.getMaterialId() > 0)
                .filter(c -> c.getText() != null && !c.getText().isBlank()).toList();
        if (rows.isEmpty()) return List.of();
        var ids = rows.stream().map(MaterialChunk::getMaterialId).distinct().toList();
        var documents = materials.findAllById(ids).stream()
                .collect(Collectors.toMap(Material::getId, Function.identity()));
        List<IndexedPassage> result = new ArrayList<>();
        for (var row : rows) {
            Material document = documents.get(row.getMaterialId());
            if (!validSource(document, courseId, row.getPage())) continue;
            result.add(new IndexedPassage(row, new RetrievedPassage(document.getId(), document.getTitle(),
                    row.getPage(), row.getText())));
        }
        return result;
    }

    static boolean validSource(Material document, Long courseId, Integer page) {
        return document != null && !document.isIndexingFailed() && courseId.equals(document.getCourseId())
                && document.getTitle() != null && !document.getTitle().isBlank()
                && page != null && page > 0 && document.getPageCount() != null && page <= document.getPageCount()
                && ("pdf".equalsIgnoreCase(document.getFileType())
                    || ("txt".equalsIgnoreCase(document.getFileType()) && page == 1));
    }
}
