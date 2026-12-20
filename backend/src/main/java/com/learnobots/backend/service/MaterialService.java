package com.learnobots.backend.service;

import com.learnobots.backend.dto.MaterialView;
import com.learnobots.backend.entity.Material;
import com.learnobots.backend.entity.MaterialChunk;
import com.learnobots.backend.rag.HashingEmbedder;
import com.learnobots.backend.rag.TextChunker;
import com.learnobots.backend.rag.VectorCodec;
import com.learnobots.backend.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
public class MaterialService {

    private final CourseRepository courseRepository;
    private final MaterialRepository materialRepository;
    private final MaterialChunkRepository chunkRepository;
    private final ProgressRepository progressRepository;
    private final MessageSourceRepository sourceRepository;
    private final TextChunker chunker;
    private final HashingEmbedder embedder;
    private final String storageDir;

    public MaterialService(CourseRepository courseRepository,
                           MaterialRepository materialRepository,
                           MaterialChunkRepository chunkRepository,
                           ProgressRepository progressRepository,
                           MessageSourceRepository sourceRepository,
                           TextChunker chunker,
                           HashingEmbedder embedder,
                           @Value("${materials.storage.dir:uploads}") String storageDir) {
        this.courseRepository = courseRepository;
        this.materialRepository = materialRepository;
        this.chunkRepository = chunkRepository;
        this.progressRepository = progressRepository;
        this.sourceRepository = sourceRepository;
        this.chunker = chunker;
        this.embedder = embedder;
        this.storageDir = storageDir;
    }

    @Transactional
    public MaterialView upload(Long courseId, String title, MultipartFile file) {
        if (!courseRepository.existsById(courseId)) {
            throw new NoSuchElementException("Course not found.");
        }
        MaterialUpload upload = MaterialUpload.read(title, file);
        Path stored = store(upload.bytes(), upload.type());
        try {
            Material m = new Material();
            m.setCourseId(courseId);
            m.setTitle(upload.title());
            m.setFileType(upload.type());
            m.setFileSize((long) upload.bytes().length);
            m.setFileReference(stored.toString());
            m.setPageCount(upload.pages().size());
            m = materialRepository.save(m);
            saveChunks(m, upload.pages());
            return MaterialView.from(m);
        } catch (RuntimeException e) {
            deleteFile(stored.toString());
            throw e;
        }
    }

    public List<MaterialView> list(Long courseId) {
        if (!courseRepository.existsById(courseId)) {
            throw new NoSuchElementException("Course not found.");
        }
        return materialRepository.findByCourseId(courseId).stream()
                .map(MaterialView::from).toList();
    }

    public MaterialView get(Long id) {
        return MaterialView.from(find(id));
    }

    public MaterialView rename(Long id, String title) {
        if (title == null || title.isBlank() || title.trim().length() > 255) {
            throw new RequestValidationException("Title must be between 1 and 255 characters.");
        }
        Material m = find(id);
        m.setTitle(title.trim());
        return MaterialView.from(materialRepository.save(m));
    }

    // FR-38: remove the file, its chunks, its progress records and the sources pointing to it.
    @Transactional
    public void delete(Long id) {
        Material m = materialRepository.findForDeletionById(id)
                .orElseThrow(() -> new NoSuchElementException("Material not found."));
        sourceRepository.deleteAll(sourceRepository.findByMaterialId(id));
        progressRepository.deleteAll(progressRepository.findByMaterialId(id));
        chunkRepository.deleteByMaterialId(id);
        materialRepository.delete(m);
        deleteFile(m.getFileReference());
    }

    private Material find(Long id) {
        return materialRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Material not found."));
    }

    // Each page is cut into overlapping, sentence-aware chunks. Every chunk is embedded once,
    // here, so a question only has to embed itself.
    private void saveChunks(Material m, List<String> pages) {
        List<MaterialChunk> chunks = new ArrayList<>();
        for (int i = 0; i < pages.size(); i++) {
            for (String piece : chunker.split(pages.get(i))) {
                MaterialChunk c = new MaterialChunk();
                c.setCourseId(m.getCourseId());
                c.setMaterialId(m.getId());
                c.setPage(i + 1);
                c.setText(piece);
                c.setEmbedding(VectorCodec.encode(embedder.embed(piece)));
                c.setEmbeddingVersion(HashingEmbedder.VERSION);
                chunks.add(c);
            }
        }
        chunkRepository.saveAll(chunks);
    }

    // The stored name is random, so the uploaded file name can never break out of the folder.
    private Path store(byte[] bytes, String type) {
        try {
            Path dir = Path.of(storageDir).toAbsolutePath();
            Files.createDirectories(dir);
            Path target = dir.resolve(UUID.randomUUID() + "." + type);
            Files.write(target, bytes);
            return target;
        } catch (IOException e) {
            throw new IllegalStateException("Could not store the file.", e);
        }
    }

    private void deleteFile(String reference) {
        try {
            if (reference != null) {
                Files.deleteIfExists(Path.of(reference));
            }
        } catch (IOException ignored) {
            // The database rows are already gone; a leftover file is harmless.
        }
    }
}