package com.whrm.records;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Local filesystem implementation of StorageService using random UUID filenames. */
@Service
public class LocalStorageService implements StorageService {

    private final Path rootDir;

    /** Constructor reading STORAGE_LOCAL_PATH from config/env. */
    public LocalStorageService(
            @Value("${whrm.storage-local-path:/tmp/whrm-uploads}") String storagePath) {
        this.rootDir = Paths.get(storagePath).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.rootDir);
        } catch (IOException ex) {
            throw new StorageException("Could not initialize storage directory", ex);
        }
    }

    @Override
    public StoredFile store(InputStream data, String originalFilename, String mimeType) {
        String safeOriginal = sanitizeFilename(originalFilename);
        String ext = extractExtension(safeOriginal, mimeType);
        String ref = UUID.randomUUID() + ext;
        Path target = resolveSafe(ref);
        try {
            Files.copy(data, target, StandardCopyOption.REPLACE_EXISTING);
            return new StoredFile(ref, safeOriginal, mimeType);
        } catch (IOException ex) {
            throw new StorageException("Failed to store uploaded file", ex);
        }
    }

    @Override
    public InputStream retrieve(String fileReference) {
        Path target = resolveSafe(fileReference);
        if (!Files.exists(target)) {
            throw new StorageException("Stored file not found: " + fileReference);
        }
        try {
            return Files.newInputStream(target);
        } catch (IOException ex) {
            throw new StorageException("Failed to read stored file", ex);
        }
    }

    @Override
    public void delete(String fileReference) {
        if (fileReference == null || fileReference.isBlank()) {
            return;
        }
        try {
            Files.deleteIfExists(resolveSafe(fileReference));
        } catch (IOException ex) {
            throw new StorageException("Failed to delete stored file", ex);
        }
    }

    private Path resolveSafe(String fileReference) {
        Path resolved = rootDir.resolve(fileReference).normalize();
        if (!resolved.startsWith(rootDir)) {
            throw new StorageException("Invalid file reference path");
        }
        return resolved;
    }

    private String sanitizeFilename(String name) {
        if (name == null || name.isBlank()) {
            return "attachment";
        }
        return Paths.get(name).getFileName().toString()
                .replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private String extractExtension(String filename, String mimeType) {
        int dot = filename.lastIndexOf('.');
        if (dot > 0 && dot < filename.length() - 1) {
            String ext = filename.substring(dot).toLowerCase();
            if (ext.equals(".pdf") || ext.equals(".jpg")
                    || ext.equals(".jpeg") || ext.equals(".png")) {
                return ext;
            }
        }
        return switch (mimeType) {
            case "application/pdf" -> ".pdf";
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            default -> "";
        };
    }
}
