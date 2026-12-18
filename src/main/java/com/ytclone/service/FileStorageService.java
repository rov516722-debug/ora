package com.ytclone.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorageService {

    private static final Set<String> ALLOWED_VIDEO_EXT = Set.of(".mp4", ".webm", ".ogg", ".mov", ".m4v");
    private static final Set<String> ALLOWED_IMAGE_EXT = Set.of(".jpg", ".jpeg", ".png", ".webp", ".gif");

    private final Path videosDir;
    private final Path thumbnailsDir;

    public FileStorageService(@Value("${app.storage.upload-dir:./uploads}") String uploadDir) {
        Path root = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.videosDir = root.resolve("videos");
        this.thumbnailsDir = root.resolve("thumbnails");
        try {
            Files.createDirectories(videosDir);
            Files.createDirectories(thumbnailsDir);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize upload directories", ex);
        }
    }

    public String storeVideo(MultipartFile file) {
        return store(file, videosDir, ALLOWED_VIDEO_EXT, "video");
    }

    public String storeThumbnail(MultipartFile file) {
        return store(file, thumbnailsDir, ALLOWED_IMAGE_EXT, "thumbnail");
    }

    public Path resolveVideo(String filename) {
        return resolveSafe(videosDir, filename);
    }

    public Path resolveThumbnail(String filename) {
        return resolveSafe(thumbnailsDir, filename);
    }

    public void deleteQuietly(Path path) {
        if (path != null) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException ignored) {
            }
        }
    }

    private String store(MultipartFile file, Path targetDir, Set<String> allowedExtensions, String label) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uploaded " + label + " file is empty");
        }
        String original = file.getOriginalFilename();
        String ext = extractExtension(original);
        if (!allowedExtensions.contains(ext)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Unsupported " + label + " format (" + ext + "). Allowed: " + allowedExtensions
            );
        }
        String storedName = UUID.randomUUID() + ext;
        Path dest = resolveSafe(targetDir, storedName);
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, dest, StandardCopyOption.REPLACE_EXISTING);
            return storedName;
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to save " + label);
        }
    }

    private Path resolveSafe(Path dir, String filename) {
        Path resolved = dir.resolve(filename).normalize();
        if (!resolved.startsWith(dir)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid file path");
        }
        return resolved;
    }

    private String extractExtension(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        return dot >= 0 ? filename.substring(dot).toLowerCase() : "";
    }
}
