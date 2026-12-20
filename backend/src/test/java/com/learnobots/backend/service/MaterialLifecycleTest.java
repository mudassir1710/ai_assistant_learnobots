package com.learnobots.backend.service;

import com.learnobots.backend.entity.*;
import com.learnobots.backend.rag.HashingEmbedder;
import com.learnobots.backend.rag.TextChunker;
import com.learnobots.backend.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.transaction.support.TransactionSynchronization.*;

// Real files with simulated transaction outcomes. MaterialTransactionTests exercises real MySQL.
class MaterialLifecycleTest {
    private final CourseRepository courses = mock(CourseRepository.class);
    private final MaterialRepository materials = mock(MaterialRepository.class);
    private final MaterialChunkRepository chunks = mock(MaterialChunkRepository.class);
    private final ProgressRepository progress = mock(ProgressRepository.class);
    private final MessageSourceRepository sources = mock(MessageSourceRepository.class);
    private final Material notes = new Material();
    private final MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", new byte[]{65});
    @TempDir Path dir;
    private MaterialService service;

    @BeforeEach
    void setup() {
        TransactionSynchronizationManager.initSynchronization();
        ReflectionTestUtils.setField(notes, "id", 7L);
        notes.setCourseId(1L);
        notes.setTitle("Notes");
        when(materials.findForUpdateById(7L)).thenReturn(Optional.of(notes));
        when(materials.save(any())).thenAnswer(call -> call.getArgument(0));
        when(courses.existsById(1L)).thenReturn(true);
        when(courses.findForShareById(1L)).thenReturn(Optional.of(new Course()));
        service = serviceAt(dir);
    }

    private MaterialService serviceAt(Path root) {
        return new MaterialService(courses, materials, chunks, progress, sources,
                new TextChunker(900, 150), new HashingEmbedder(512), new MaterialFiles(root.toString()));
    }

    @AfterEach
    void finish() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void renameTrimsAndPreservesMaterialIdentity() {
        assertThrows(RequestValidationException.class, () -> service.rename(7L, " "));
        assertThrows(RequestValidationException.class, () -> service.rename(7L, "a".repeat(256)));
        var result = service.rename(7L, "  Revised  ");
        assertEquals(7L, result.id());
        assertEquals("Revised", result.title());
        verify(materials).save(notes);
        verifyNoInteractions(chunks, progress, sources);
    }

    @Test
    void temporaryEmbeddingFailureKeepsFileAndMarksRowWithoutSavingPartialChunks() throws IOException {
        var embedder = mock(HashingEmbedder.class);
        when(embedder.embed(anyString())).thenThrow(new IllegalStateException("synthetic"));
        var failing = new MaterialService(courses, materials, chunks, progress, sources,
                new TextChunker(900, 150), embedder, new MaterialFiles(dir.toString()));
        var view = failing.upload(1L, null, file);
        assertTrue(view.indexingFailed());
        var saved = org.mockito.ArgumentCaptor.forClass(Material.class);
        verify(materials).save(saved.capture());
        assertTrue(saved.getValue().isIndexingFailed());
        assertFalse(IndexedPassage.validSource(saved.getValue(), 1L, 1));
        verifyNoInteractions(chunks);
        TransactionSynchronizationUtils.triggerAfterCompletion(STATUS_COMMITTED);
        assertEquals(1, countFiles());
    }

    @Test
    void indexingFailureRemovesUploadOnRollback() throws IOException {
        when(chunks.saveAll(anyList())).thenThrow(new DataIntegrityViolationException("synthetic"));
        assertThrows(DataIntegrityViolationException.class, () -> service.upload(1L, null, file));
        assertEquals(1, countFiles());
        TransactionSynchronizationUtils.triggerAfterCompletion(STATUS_ROLLED_BACK);
        assertEquals(0, countFiles());
    }

    @Test
    void lateRollbackCleansUpAfterServiceReturns() throws IOException {
        service.upload(1L, null, file);
        TransactionSynchronizationUtils.triggerAfterCompletion(STATUS_ROLLED_BACK);
        assertEquals(0, countFiles());
    }

    @Test
    void storageFailurePreventsDatabaseWrites() throws IOException {
        var blocked = serviceAt(Files.createFile(dir.resolve("blocked")));
        assertThrows(IllegalStateException.class, () -> blocked.upload(1L, null, file));
        verifyNoInteractions(materials, chunks, progress, sources);
    }

    @Test
    void deleteRemovesReferencesAndCleansUpAfterCommit() throws IOException {
        notes.setFileReference(Files.createFile(dir.resolve("a.txt")).toString());
        var citations = List.of(new MessageSource());
        var rows = List.of(new Progress());
        when(sources.findByMaterialId(7L)).thenReturn(citations);
        when(progress.findByMaterialId(7L)).thenReturn(rows);
        service.delete(7L);
        verify(sources).deleteAll(citations);
        verify(progress).deleteAll(rows);
        verify(chunks).deleteByMaterialId(7L);
        verify(materials).delete(notes);
        assertEquals(1, countFiles());
        TransactionSynchronizationUtils.triggerAfterCompletion(STATUS_COMMITTED);
        assertEquals(0, countFiles());
    }

    @Test
    void deleteRestoresStagedFileOnDatabaseFailure() throws IOException {
        Path original = Files.writeString(dir.resolve("a.txt"), "saved content");
        notes.setFileReference(original.toString());
        doThrow(new DataIntegrityViolationException("synthetic")).when(materials).delete(notes);
        assertThrows(DataIntegrityViolationException.class, () -> service.delete(7L));
        assertFalse(Files.exists(original));
        TransactionSynchronizationUtils.triggerAfterCompletion(STATUS_ROLLED_BACK);
        assertEquals("saved content", Files.readString(original));
        assertEquals(1, countFiles());
    }

    @Test
    void failedStagingDoesNotOverwriteExistingFilesOrDeleteRows() throws IOException {
        Path original = Files.createFile(dir.resolve("a.txt"));
        notes.setFileReference(original.toString());
        Files.createFile(dir.resolve("a.txt.pending-delete"));
        assertThrows(IllegalStateException.class, () -> service.delete(7L));
        assertTrue(Files.exists(original));
        notes.setFileReference(dir.resolve("../outside.txt").toString());
        assertThrows(IllegalStateException.class, () -> service.delete(7L));
        verifyNoInteractions(sources, chunks, progress);
        verify(materials, never()).delete(any());
    }

    @Test
    void interruptedDeletionKeepsTheRowAndStagedFileForReconciliation() throws IOException {
        Path staged = Files.writeString(dir.resolve("a.txt.pending-delete"), "saved content");
        notes.setFileReference(dir.resolve("a.txt").toString());
        assertThrows(IllegalStateException.class, () -> service.delete(7L));
        assertEquals("saved content", Files.readString(staged));
        verifyNoInteractions(sources, chunks, progress);
        verify(materials, never()).delete(any());
    }

    @Test
    void courseDeletionRestoresAlreadyStagedFilesIfAnotherFileCannotMove() throws IOException {
        var admin = new CourseAdminService(courses, materials, chunks, progress,
                mock(ChatSessionRepository.class), mock(ChatMessageRepository.class),
                sources, new MaterialFiles(dir.toString()));
        Path first = Files.writeString(dir.resolve("first.txt"), "first");
        notes.setFileReference(first.toString());
        Material blocked = new Material();
        blocked.setFileReference(Files.createFile(dir.resolve("second.txt")).toString());
        Files.createFile(dir.resolve("second.txt.pending-delete"));
        when(courses.findForDeletionById(1L)).thenReturn(Optional.of(new Course()));
        when(materials.findForDeletionByCourseId(1L)).thenReturn(List.of(notes, blocked));
        assertThrows(IllegalStateException.class, () -> admin.delete(1L));
        TransactionSynchronizationUtils.triggerAfterCompletion(STATUS_ROLLED_BACK);
        assertEquals("first", Files.readString(first));
        verify(courses, never()).deleteById(any());
        verify(materials, never()).deleteAll(anyList());
    }

    private long countFiles() throws IOException {
        try (var paths = Files.list(dir)) {
            return paths.count();
        }
    }
}
