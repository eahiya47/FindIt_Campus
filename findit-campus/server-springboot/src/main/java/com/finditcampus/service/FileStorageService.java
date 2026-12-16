package com.finditcampus.service;

import com.finditcampus.exception.ApiException;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

@Service
public class FileStorageService {

    private static final Set<String> ALLOWED_TYPES = Set.of(
        "image/jpeg", "image/png", "image/webp", "image/gif"
    );
    private static final int MAX_FILES = 5;
    private static final long MAX_FILE_SIZE = 5L * 1024 * 1024;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Path uploadDir;

    public FileStorageService(@Value("${app.upload-dir:uploads}") String uploadDir) {
        this.uploadDir = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @PostConstruct
    void init() throws IOException {
        Files.createDirectories(uploadDir);
    }

    public Path getUploadDir() {
        return uploadDir;
    }

    public List<String> storeImages(List<MultipartFile> files) {
        if (files == null || files.isEmpty()) return List.of();
        List<MultipartFile> nonEmpty = files.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (nonEmpty.size() > MAX_FILES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Maximum 5 images are allowed");
        }

        List<String> urls = new ArrayList<>();
        for (MultipartFile file : nonEmpty) {
            String contentType = file.getContentType();
            if (contentType == null || !ALLOWED_TYPES.contains(contentType.toLowerCase())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Only jpeg, png, webp or gif images are allowed");
            }
            if (file.getSize() > MAX_FILE_SIZE) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Each image must be 5MB or smaller");
            }

            String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
            int dot = original.lastIndexOf('.');
            String ext = dot >= 0 ? original.substring(dot).toLowerCase() : "";

            byte[] bytes = new byte[6];
            RANDOM.nextBytes(bytes);
            String filename = System.currentTimeMillis() + "-" + HexFormat.of().formatHex(bytes) + ext;

            try {
                Path target = uploadDir.resolve(filename).normalize();
                file.transferTo(target);
                urls.add("/uploads/" + filename);
            } catch (IOException e) {
                throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to store uploaded image");
            }
        }
        return urls;
    }

    public void deleteImageByUrl(String url) {
        if (url == null || url.isBlank()) return;
        String filename = Paths.get(url).getFileName().toString();
        try {
            Files.deleteIfExists(uploadDir.resolve(filename).normalize());
        } catch (IOException ignored) {
        }
    }
}
