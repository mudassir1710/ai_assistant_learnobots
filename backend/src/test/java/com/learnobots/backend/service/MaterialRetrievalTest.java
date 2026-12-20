package com.learnobots.backend.service;

import com.learnobots.backend.entity.Course;
import com.learnobots.backend.entity.Material;
import com.learnobots.backend.entity.MaterialChunk;
import com.learnobots.backend.rag.HashingEmbedder;
import com.learnobots.backend.rag.HybridRanker;
import com.learnobots.backend.rag.TextChunker;
import com.learnobots.backend.rag.VectorCodec;
import com.learnobots.backend.repository.*;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MaterialRetrievalTest {
    private final CourseRepository courses = mock(CourseRepository.class);
    private final MaterialRepository materials = mock(MaterialRepository.class);
    private final MaterialChunkRepository chunks = mock(MaterialChunkRepository.class);
    private final HashingEmbedder embedder = new HashingEmbedder(512);
    private MaterialService service;

    @TempDir Path dir;

    @BeforeEach
    void setup() {
        TransactionSynchronizationManager.initSynchronization();
        when(courses.findForShareById(anyLong())).thenReturn(Optional.of(new Course()));
        when(courses.existsById(1L)).thenReturn(true);
        when(courses.existsById(2L)).thenReturn(true);
        service = new MaterialService(courses, materials, chunks, mock(ProgressRepository.class),
                mock(MessageSourceRepository.class), new TextChunker(900, 150), embedder, new MaterialFiles(dir.toString()));
    }

    @AfterEach
    void clearSynchronization() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void pdfAndTxtIndexAndRetrieveTheRightCourseAndPage() throws IOException {
        List<MaterialChunk> stored = new ArrayList<>();
        when(materials.save(any())).thenAnswer(call -> {
            Material m = call.getArgument(0);
            ReflectionTestUtils.setField(m, "id", 10L + m.getCourseId());
            when(materials.findAllById(List.of(m.getId()))).thenReturn(List.of(m));
            return m;
        });
        when(chunks.saveAll(anyList())).thenAnswer(call -> {
            List<MaterialChunk> rows = call.getArgument(0);
            stored.addAll(rows);
            return rows;
        });
        when(chunks.findByCourseId(anyLong())).thenAnswer(call -> stored.stream()
                .filter(c -> c.getCourseId().equals(call.getArgument(0))).toList());

        var pdf = service.upload(1L, "Python", new MockMultipartFile("file", "loops.pdf",
                "application/pdf", pdf("Variables store values", "Python loops repeat instructions")));
        var txt = service.upload(2L, null, new MockMultipartFile("file", "Java.txt", "text/plain",
                "Java loops repeat statements".getBytes(StandardCharsets.UTF_8)));
        assertEquals(2, pdf.pageCount());
        assertEquals(1, txt.pageCount());
        assertEquals(3, stored.size());
        for (MaterialChunk chunk : stored) {
            assertEquals(HashingEmbedder.VERSION, chunk.getEmbeddingVersion());
            assertArrayEquals(embedder.embed(chunk.getText()), VectorCodec.decode(chunk.getEmbedding()));
        }

        var retriever = new HybridCourseRetriever(chunks, materials,
                new HybridRanker(embedder, HybridRanker.Config.defaults()));
        var hits = retriever.retrieveDetailed(1L, "loops repeat");
        assertEquals(1, hits.size());
        var hit = hits.getFirst();
        assertTrue(hit.bm25() > 0 && hit.cosine() > 0);
        assertEquals(pdf.id(), hit.passage().resourceId());
        assertEquals("Python", hit.passage().title());
        assertEquals(2, hit.passage().page());
        assertTrue(hit.passage().text().contains("Python loops"));
        var other = retriever.retrieve(2L, "loops repeat");
        assertEquals(List.of(new RetrievedPassage(txt.id(), "Java.txt", 1, "Java loops repeat statements")), other);
        assertTrue(retriever.retrieve(3L, "loops repeat").isEmpty());
    }

    @Test
    void invalidChunkReferencesAreExcludedBeforeEitherRetrieverRanksThem() {
        var notes = document(7L, 1L, "Python");
        var foreign = document(8L, 2L, "Other course");
        var blank = document(9L, 1L, " ");
        when(materials.findAllById(any())).thenReturn(List.of(notes, foreign, blank));
        when(chunks.findByCourseId(1L)).thenReturn(List.of(
                chunk(2L, 7L, 1, "loops in a foreign chunk"),
                chunk(1L, 8L, 1, "loops from another course"),
                chunk(1L, 9L, 1, "loops with missing title"),
                chunk(1L, 10L, 1, "loops from deleted material"),
                chunk(1L, 7L, 0, "loops with page zero"),
                chunk(1L, 7L, null, "loops without a page"),
                chunk(1L, 7L, 2, "loops beyond the last page"),
                chunk(1L, 7L, 1, "loops repeat code")));
        CourseRetriever hybrid = new HybridCourseRetriever(chunks, materials,
                new HybridRanker(embedder, HybridRanker.Config.defaults()));
        for (var retriever : List.of(hybrid, new KeywordCourseRetriever(chunks, materials))) {
            assertEquals(List.of(new RetrievedPassage(7L, "Python", 1, "loops repeat code")),
                    retriever.retrieve(1L, "loops"));
            assertTrue(retriever.retrieve(1L, "photosynthesis").isEmpty());
        }
    }

    @Test
    void staleVectorIsRecomputedForRetrievalAndBackfillRefreshesTheStoredVersion() {
        var row = chunk(1L, 7L, 1, "loops repeat code");
        row.setEmbeddingVersion(HashingEmbedder.VERSION - 1);
        row.setEmbedding(VectorCodec.encode(embedder.embed("photosynthesis")));
        when(materials.findAllById(List.of(7L))).thenReturn(List.of(document(7L, 1L, "Python")));
        when(chunks.findByCourseId(1L)).thenReturn(List.of(row));
        var hybrid = new HybridCourseRetriever(chunks, materials, new HybridRanker(embedder, HybridRanker.Config.defaults()));
        assertTrue(hybrid.retrieve(1L, "photosynthesis").isEmpty());
        when(chunks.findByEmbeddingVersionIsNullOrEmbeddingVersionNot(HashingEmbedder.VERSION)).thenReturn(List.of(row));
        new EmbeddingBackfill(chunks, embedder).run(null);
        verify(chunks).saveAll(List.of(row));
        assertEquals(HashingEmbedder.VERSION, row.getEmbeddingVersion());
        assertArrayEquals(embedder.embed(row.getText()), VectorCodec.decode(row.getEmbedding()));
    }

    private static Material document(Long id, Long courseId, String title) {
        Material m = new Material();
        ReflectionTestUtils.setField(m, "id", id);
        m.setCourseId(courseId);
        m.setTitle(title);
        m.setFileType("txt");
        m.setPageCount(1);
        return m;
    }

    private static MaterialChunk chunk(Long courseId, Long materialId, Integer page, String text) {
        var row = new MaterialChunk();
        row.setCourseId(courseId);
        row.setMaterialId(materialId);
        row.setPage(page);
        row.setText(text);
        return row;
    }

    @Test
    void rejectsUnreadableUploadsBeforeIndexing() throws IOException {
        for (var file : List.of(new MockMultipartFile("file", "invalid.pdf", "application/pdf", new byte[]{1}),
                new MockMultipartFile("file", "empty.pdf", "application/pdf", pdf(" ")),
                new MockMultipartFile("file", "blank.txt", "text/plain", new byte[]{32}))) {
            assertThrows(RequestValidationException.class, () -> service.upload(1L, "Notes", file));
        }
        verifyNoInteractions(materials, chunks);
    }

    @Test
    void malformedBinaryDisguisedAndEmptyFilesLeaveNothingBehind() throws IOException {
        for (var file : List.of(
                new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]),
                new MockMultipartFile("file", "notes.exe", "text/plain", new byte[]{65}),
                new MockMultipartFile("file", "notes.txt", "image/png", new byte[]{65}),
                new MockMultipartFile("file", "bad.txt", "text/plain", new byte[]{65, 0, 66}),
                new MockMultipartFile("file", "bad.txt", "text/plain", new byte[]{65, (byte) 0xff}),
                new MockMultipartFile("file", "hidden.txt", null, "\uFEFF\u200B".getBytes(StandardCharsets.UTF_8)),
                new MockMultipartFile("file", "fake.txt", null, "%PDF-1.4".getBytes(StandardCharsets.UTF_8)),
                new MockMultipartFile("file", "fake.pdf", null, "%PDF-1.4".getBytes(StandardCharsets.UTF_8)))) {
            assertThrows(RequestValidationException.class, () -> service.upload(1L, null, file));
        }
        verifyNoInteractions(materials, chunks);
        try (var paths = Files.list(dir)) {
            assertEquals(0, paths.count());
        }
    }

    @Test
    void acceptsExactByteLimitAndRejectsOneMoreEvenWithUnderreportedSize() throws IOException {
        // PDF whitespace before startxref leaves all referenced offsets intact.
        byte[] original = pdf("Notes");
        int split = new String(original, StandardCharsets.ISO_8859_1).lastIndexOf("startxref");
        byte[] padded = Arrays.copyOf(original, 10 * 1024 * 1024);
        int suffix = padded.length - (original.length - split);
        Arrays.fill(padded, split, suffix, (byte) ' ');
        System.arraycopy(original, split, padded, suffix, original.length - split);
        var upload = MaterialUpload.read(null, new MockMultipartFile("file", "notes.PDF", null, padded));
        assertEquals(10_485_760, upload.bytes().length);
        assertTrue(upload.pages().getFirst().contains("Notes"));
        byte[] tooLarge = Arrays.copyOf(padded, padded.length + 1);
        var large = new MockMultipartFile("file", "large.pdf", null, tooLarge);
        var hidden = new MockMultipartFile("file", "hidden.pdf", null, tooLarge) {
            @Override public long getSize() { return 1; }
        };
        assertThrows(MaxUploadSizeExceededException.class, () -> service.upload(1L, null, large));
        assertThrows(MaxUploadSizeExceededException.class, () -> service.upload(1L, null, hidden));
        verifyNoInteractions(materials, chunks);
    }

    @Test
    void extractedTextLimitCountsCharactersIndependentlyOfBytes() {
        String text = "\u00e9".repeat(1_000_000);
        var accepted = new MockMultipartFile("file", "dir/notes.TXT", "text/plain; charset=UTF-8",
                text.getBytes(StandardCharsets.UTF_8));
        var result = MaterialUpload.read(null, accepted);
        assertEquals("notes.TXT", result.title());
        assertEquals(List.of(text), result.pages());
        var tooLong = new MockMultipartFile("file", "x.txt", null, (text + "x").getBytes(StandardCharsets.UTF_8));
        assertThrows(RequestValidationException.class, () -> service.upload(1L, null, tooLong));
        verifyNoInteractions(materials, chunks);
    }

    @Test
    void blankPagesDoNotRenumberLaterText() throws IOException {
        var upload = MaterialUpload.read("  Notes  ", new MockMultipartFile("file", "x.pdf",
                "application/octet-stream", pdf(null, "Second page")));
        assertEquals("Notes", upload.title());
        assertEquals(2, upload.pages().size());
        assertTrue(upload.pages().getFirst().isBlank());
        assertTrue(upload.pages().getLast().contains("Second page"));
    }

    private static byte[] pdf(String... pages) throws IOException {
        try (var document = new PDDocument(); var output = new ByteArrayOutputStream()) {
            var font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (String text : pages) {
                PDPage page = new PDPage();
                document.addPage(page);
                if (text == null) continue;
                try (var stream = new PDPageContentStream(document, page)) {
                    stream.beginText();
                    stream.setFont(font, 12);
                    stream.newLineAtOffset(40, 700);
                    stream.showText(text);
                    stream.endText();
                }
            }
            document.save(output);
            return output.toByteArray();
        }
    }
}
