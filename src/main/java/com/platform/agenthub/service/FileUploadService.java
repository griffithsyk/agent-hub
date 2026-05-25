package com.platform.agenthub.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class FileUploadService {

    private static final Logger log = LoggerFactory.getLogger(FileUploadService.class);

    private static final long MAX_FILE_SIZE = 50 * 1024 * 1024; // 50MB

    private static final java.util.Set<String> ALLOWED_EXTENSIONS = Collections.unmodifiableSet(
            new java.util.HashSet<>(java.util.Arrays.asList(
                    "pdf", "jpg", "jpeg", "png", "gif", "bmp", "webp",
                    "doc", "docx", "xls", "xlsx", "ppt", "pptx",
                    "txt", "csv", "zip", "rar", "7z"
            ))
    );

    private static final java.util.Map<String, String> MIME_TYPES;
    static {
        java.util.Map<String, String> m = new java.util.HashMap<>();
        m.put("pdf", "application/pdf");
        m.put("jpg", "image/jpeg");
        m.put("jpeg", "image/jpeg");
        m.put("png", "image/png");
        m.put("gif", "image/gif");
        m.put("bmp", "image/bmp");
        m.put("webp", "image/webp");
        m.put("doc", "application/msword");
        m.put("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        m.put("xls", "application/vnd.ms-excel");
        m.put("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        m.put("txt", "text/plain");
        m.put("csv", "text/csv");
        m.put("zip", "application/zip");
        MIME_TYPES = Collections.unmodifiableMap(m);
    }

    private final Path uploadDir;

    public FileUploadService(@Value("${file.upload.storage-path:data/uploads}") String storagePath) {
        this.uploadDir = Paths.get(storagePath).toAbsolutePath();
        try {
            Files.createDirectories(this.uploadDir);
            log.info("文件上传目录: {}", this.uploadDir);
        } catch (IOException e) {
            throw new RuntimeException("无法创建上传目录: " + this.uploadDir, e);
        }
    }

    public Map<String, Object> upload(String originalFilename, InputStream inputStream, String planId) throws IOException {
        if (originalFilename == null || originalFilename.isEmpty()) {
            throw new IllegalArgumentException("文件名不能为空");
        }

        String extension = getExtension(originalFilename).toLowerCase();
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException("不支持的文件类型: " + extension);
        }

        String fileId = UUID.randomUUID().toString().substring(0, 8);
        String timestamp = Instant.now().toString().substring(0, 10).replace("-", "");
        String safeName = originalFilename.replaceAll("[^a-zA-Z0-9._\\-\\u4e00-\\u9fa5]", "_");
        String storedName = timestamp + "_" + fileId + "_" + safeName;

        Path planDir = planId != null && !planId.isEmpty()
                ? uploadDir.resolve(planId)
                : uploadDir;
        Files.createDirectories(planDir);

        Path targetFile = planDir.resolve(storedName);
        long size;
        try (InputStream is = inputStream) {
            size = Files.copy(is, targetFile, StandardCopyOption.REPLACE_EXISTING);
        }

        if (size > MAX_FILE_SIZE) {
            Files.deleteIfExists(targetFile);
            throw new IllegalArgumentException("文件大小超过限制 (最大 50MB)");
        }

        String relativePath = planId != null && !planId.isEmpty()
                ? planId + "/" + storedName
                : storedName;

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("file_id", fileId);
        result.put("original_name", originalFilename);
        result.put("stored_name", storedName);
        result.put("relative_path", relativePath);
        result.put("url", "/uploads/" + relativePath);
        result.put("size", size);
        result.put("content_type", MIME_TYPES.getOrDefault(extension, "application/octet-stream"));
        result.put("extension", extension);
        result.put("uploaded_at", Instant.now().toString());
        return result;
    }

    public Path resolvePath(String relativePath) {
        Path resolved = uploadDir.resolve(relativePath).normalize();
        if (!resolved.startsWith(uploadDir)) {
            throw new SecurityException("非法文件路径");
        }
        return resolved;
    }

    public boolean exists(String relativePath) {
        return Files.exists(resolvePath(relativePath));
    }

    private String getExtension(String filename) {
        int dotIndex = filename.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == filename.length() - 1) {
            return "";
        }
        return filename.substring(dotIndex + 1);
    }
}
