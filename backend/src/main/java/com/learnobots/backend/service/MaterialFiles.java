package com.learnobots.backend.service;

import com.learnobots.backend.entity.Material;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

@Component
public class MaterialFiles {
    private static final Logger log = LoggerFactory.getLogger(MaterialFiles.class);
    private final Path root;

    public MaterialFiles(@Value("${materials.storage.dir:uploads}") String storageDir) {
        root = Path.of(storageDir).toAbsolutePath().normalize();
    }

    Path store(MaterialUpload upload) {
        requireSynchronization();
        Path target = null;
        try {
            Files.createDirectories(root);
            target = Files.createTempFile(root, "material-", "." + upload.type());
            Files.write(target, upload.bytes());
        } catch (IOException | SecurityException e) {
            if (target != null) discard(target);
            log.error("Material write failed ({})", e.getClass().getSimpleName());
            throw new IllegalStateException("Could not store the file.");
        }
        Path stored = target;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) discard(stored);
                if (status == STATUS_UNKNOWN) log.error("Check upload after uncertain commit: {}", stored.getFileName());
            }
        });
        return stored;
    }

    // A rename in the same directory can be reversed if a later database operation fails.
    void stageDeletion(Material material) {
        if (material.getFileReference() == null) return;
        requireSynchronization();
        Path original = Path.of(material.getFileReference()).toAbsolutePath().normalize();
        if (!root.equals(original.getParent())) {
            throw new IllegalStateException("Invalid material storage location.");
        }
        Path staged = original.resolveSibling(original.getFileName() + ".pending-delete");
        if (Files.notExists(original, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.notExists(staged, LinkOption.NOFOLLOW_LINKS)) return;
            // A previous attempt may have stopped before its completion callback ran.
            log.error("Check staged file for material {} before retrying deletion", material.getId());
            throw new IllegalStateException("Material file recovery is pending.");
        }
        if (!Files.isRegularFile(original, LinkOption.NOFOLLOW_LINKS)) {
            throw new IllegalStateException("Invalid material file.");
        }
        try {
            Files.move(original, staged);
        } catch (IOException | SecurityException e) {
            log.error("Cannot stage material {} for deletion ({})", material.getId(), e.getClass().getSimpleName());
            throw new IllegalStateException("Could not remove the file.");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            // If one transaction uploads and deletes the same file, restore before upload cleanup.
            @Override public int getOrder() { return Ordered.HIGHEST_PRECEDENCE; }

            @Override public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) {
                    discard(staged);
                } else if (status == STATUS_ROLLED_BACK) {
                    try {
                        Files.move(staged, original);
                    } catch (IOException | SecurityException e) {
                        log.error("Restore staged file for material {} manually ({})",
                                material.getId(), e.getClass().getSimpleName());
                    }
                } else {
                    log.error("Check staged file for material {} after uncertain commit", material.getId());
                }
            }
        });
    }

    private static void requireSynchronization() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Material file changes require transaction synchronization.");
        }
    }

    private static void discard(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException | SecurityException e) {
            log.error("Material file cleanup needs attention: {} ({})", path.getFileName(), e.getClass().getSimpleName());
        }
    }
}
