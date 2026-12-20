package com.learnobots.backend.service;

import com.learnobots.backend.dto.MaterialView;
import com.learnobots.backend.entity.Material;
import com.learnobots.backend.entity.MaterialChunk;
import com.learnobots.backend.rag.HashingEmbedder;
import com.learnobots.backend.rag.TextChunker;
import com.learnobots.backend.rag.VectorCodec;
import com.learnobots.backend.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

@Service
public class MaterialService {
    private static final Logger log = LoggerFactory.getLogger(MaterialService.class);

    private final CourseRepository courseRepository;
    private final MaterialRepository materialRepository;
    private final MaterialChunkRepository chunkRepository;
    private final ProgressRepository progressRepository;
    private final MessageSourceRepository sourceRepository;
    private final TextChunker chunker;
    private final HashingEmbedder embedder;
    private final MaterialFiles files;

    public MaterialService(CourseRepository courseRepository,
                           MaterialRepository materialRepository,
                           MaterialChunkRepository chunkRepository,
                           ProgressRepository progressRepository,
                           MessageSourceRepository sourceRepository,
                           TextChunker chunker,
                           HashingEmbedder embedder,
                           MaterialFiles files) {
        this.courseRepository = courseRepository;
        this.materialRepository = materialRepository;
        this.chunkRepository = chunkRepository;
        this.progressRepository = progressRepository;
        this.sourceRepository = sourceRepository;
        this.chunker = chunker;
        this.embedder = embedder;
        this.files = files;
    }

    @Transactional
    public MaterialView upload(Long courseId, String title, MultipartFile file) {
        if (!courseRepository.existsById(courseId)) {
            throw new NoSuchElementException("Course not found.");
        }
        MaterialUpload upload = MaterialUpload.read(title, file);
        // A course may be deleted while parsing. Lock it only for the write phase.
        courseRepository.findForShareById(courseId)
                .orElseThrow(() -> new NoSuchElementException("Course not found."));
        Path stored = files.store(upload);
        Material m = new Material();
        m.setCourseId(courseId);
        m.setTitle(upload.title());
        m.setFileType(upload.type());
        m.setFileSize((long) upload.bytes().length);
        m.setFileReference(stored.toString());
        m.setPageCount(upload.pages().size());
        m = materialRepository.save(m);
        // UC-6: a local processing failure can keep a valid document. Never commit a partial index.
        List<MaterialChunk> chunks;
        try {
            chunks = prepareChunks(m, upload.pages());
            if (chunks.isEmpty()) throw new IllegalStateException("No searchable chunks.");
        } catch (RuntimeException failure) {
            m.setIndexingFailed(true);
            log.warn("Material {} could not be indexed ({})", m.getId(), failure.getClass().getSimpleName());
            return MaterialView.from(m);
        }
        // Database failures must still roll back the row, chunks and stored file.
        chunkRepository.saveAll(chunks);
        return MaterialView.from(m);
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

    @Transactional
    public MaterialView rename(Long id, String title) {
        if (title == null || title.isBlank() || title.strip().length() > 255) {
            throw new RequestValidationException("Title must be between 1 and 255 characters.");
        }
        Material m = materialRepository.findForUpdateById(id)
                .orElseThrow(() -> new NoSuchElementException("Material not found."));
        m.setTitle(title.strip());
        return MaterialView.from(materialRepository.save(m));
    }

    // FR-38: remove the file, its chunks, its progress records and the sources pointing to it.
    @Transactional
    public void delete(Long id) {
        Material m = materialRepository.findForUpdateById(id)
                .orElseThrow(() -> new NoSuchElementException("Material not found."));
        files.stageDeletion(m);
        sourceRepository.deleteAll(sourceRepository.findByMaterialId(id));
        progressRepository.deleteAll(progressRepository.findByMaterialId(id));
        chunkRepository.deleteByMaterialId(id);
        materialRepository.delete(m);
    }

    private Material find(Long id) {
        return materialRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Material not found."));
    }

    // Each page is cut into overlapping, sentence-aware chunks. Every chunk is embedded once,
    // here, so a question only has to embed itself.
    private List<MaterialChunk> prepareChunks(Material m, List<String> pages) {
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
        return chunks;
    }
}
