package com.platform.agenthub.controller;

import com.platform.agenthub.service.FileUploadService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

@RestController
@RequestMapping("/api/files")
public class FileUploadController {

    private static final Logger log = LoggerFactory.getLogger(FileUploadController.class);

    private final FileUploadService fileUploadService;

    public FileUploadController(FileUploadService fileUploadService) {
        this.fileUploadService = fileUploadService;
    }

    @PostMapping("/upload")
    public ResponseEntity<Map<String, Object>> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "plan_id", required = false) String planId) {

        if (file.isEmpty()) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("error", "文件不能为空");
            return ResponseEntity.badRequest().body(error);
        }

        try {
            Map<String, Object> result = fileUploadService.upload(
                    file.getOriginalFilename(),
                    file.getInputStream(),
                    planId
            );
            log.info("文件上传成功: {} -> {} (planId={})",
                    file.getOriginalFilename(), result.get("stored_name"), planId);
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("error", e.getMessage());
            return ResponseEntity.badRequest().body(error);
        } catch (IOException e) {
            log.error("文件上传失败", e);
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("error", "文件上传失败: " + e.getMessage());
            return ResponseEntity.status(500).body(error);
        }
    }

    @GetMapping("/download/{planId}/{filename}")
    public ResponseEntity<Resource> download(
            @PathVariable String planId,
            @PathVariable String filename) {
        return serveFile(planId + "/" + filename);
    }

    @GetMapping("/download/{filename}")
    public ResponseEntity<Resource> download(@PathVariable String filename) {
        return serveFile(filename);
    }

    private ResponseEntity<Resource> serveFile(String relativePath) {
        if (!fileUploadService.exists(relativePath)) {
            return ResponseEntity.notFound().build();
        }

        Path filePath = fileUploadService.resolvePath(relativePath);
        Resource resource = new FileSystemResource(filePath);

        String name = filePath.getFileName().toString();
        String contentType = MediaType.APPLICATION_OCTET_STREAM_VALUE;
        int dotIdx = name.lastIndexOf('.');
        if (dotIdx > 0) {
            String ext = name.substring(dotIdx + 1).toLowerCase();
            if (ext.equals("pdf")) contentType = MediaType.APPLICATION_PDF_VALUE;
            else if (ext.equals("jpg") || ext.equals("jpeg")) contentType = MediaType.IMAGE_JPEG_VALUE;
            else if (ext.equals("png")) contentType = MediaType.IMAGE_PNG_VALUE;
            else if (ext.equals("gif")) contentType = MediaType.IMAGE_GIF_VALUE;
            else if (ext.equals("txt")) contentType = MediaType.TEXT_PLAIN_VALUE;
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"" + name + "\"")
                .body(resource);
    }
}
