package com.recruitment.ai.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Service
public class FileStorageService {

    @Value("${app.storage.upload-dir:./uploads}")
    private String uploadDir;

    public String storeFile(MultipartFile file, String subFolder) {
        try {
            if (file == null || file.isEmpty()) throw new IllegalArgumentException("Vui lòng chọn file PDF.");
            if (file.getSize() > 10L * 1024 * 1024) throw new IllegalArgumentException("File không được vượt quá 10 MB.");
            String originalName = file.getOriginalFilename();
            if (originalName == null || !originalName.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")) {
                throw new IllegalArgumentException("Chỉ chấp nhận file PDF.");
            }
            Path targetFolder = Paths.get(uploadDir, subFolder).toAbsolutePath().normalize();
            if (!Files.exists(targetFolder)) {
                Files.createDirectories(targetFolder);
            }

            String uniqueName = UUID.randomUUID() + ".pdf";
            Path targetPath = targetFolder.resolve(uniqueName);

            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, targetPath, StandardCopyOption.REPLACE_EXISTING);
            }

            return targetPath.toAbsolutePath().toString();
        } catch (IOException e) {
            throw new RuntimeException("Lỗi khi lưu file: " + e.getMessage(), e);
        }
    }
}
