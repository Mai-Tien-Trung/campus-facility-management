package com.capstone.campus_facility_management.service.implement;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.capstone.campus_facility_management.service.CloudinaryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class CloudinaryServiceImpl implements CloudinaryService {

    private final Cloudinary cloudinary;

    // ── UPLOAD ───────────────────────────────────────────────────────────────
    @Override
    public String uploadFile(MultipartFile file, String folder) {
        validateFile(file);
        try {
            byte[] bytes = file.getBytes();
            @SuppressWarnings("unchecked")
            Map<String, Object> result = cloudinary.uploader().upload(bytes, ObjectUtils.asMap(
                    "folder",        folder,
                    "resource_type", "auto"
            ));
            String url = (String) result.get("secure_url");
            log.info("Cloudinary upload success: {}", url);
            return url;
        } catch (IOException e) {
            log.error("Cloudinary upload failed", e);
            throw new RuntimeException("Upload ảnh thất bại: " + e.getMessage(), e);
        }
    }

    // ── DELETE ───────────────────────────────────────────────────────────────
    @Override
    public void deleteFile(String publicId) {
        if (publicId == null || publicId.isBlank()) return;
        try {
            cloudinary.uploader().destroy(publicId, ObjectUtils.asMap(
                    "resource_type", "image"
            ));
            log.info("Cloudinary delete success: {}", publicId);
        } catch (IOException e) {
            // Không throw — ảnh cũ xoá thất bại không nên chặn business logic
            log.warn("Cloudinary delete failed for publicId={}: {}", publicId, e.getMessage());
        }
    }

    // ── EXTRACT PUBLIC ID ────────────────────────────────────────────────────
    /**
     * Ví dụ URL: https://res.cloudinary.com/demo/image/upload/v1234567890/equipments/abc.png
     * → publicId = "equipments/abc"
     */
    @Override
    public String extractPublicId(String url) {
        if (url == null || url.isBlank()) return null;
        try {
            String[] parts = url.split("/upload/");
            if (parts.length < 2) return null;
            String path = parts[1].replaceFirst("v\\d+/", ""); // bỏ vXXX/
            return path.substring(0, path.lastIndexOf('.'));    // bỏ extension
        } catch (Exception e) {
            log.warn("Cannot extract publicId from url={}", url);
            return null;
        }
    }

    // ── PRIVATE HELPERS ──────────────────────────────────────────────────────
    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File không được để trống.");
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new IllegalArgumentException("Chỉ chấp nhận file ảnh (image/*).");
        }
        // Giới hạn 20 MB
        if (file.getSize() > 20 * 1024 * 1024) {
            throw new IllegalArgumentException("Kích thước ảnh không được vượt quá 20 MB.");
        }
    }
}
