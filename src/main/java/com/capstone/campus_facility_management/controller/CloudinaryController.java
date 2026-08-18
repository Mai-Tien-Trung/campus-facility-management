package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.service.CloudinaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * API #16 — Upload ảnh lên Cloudinary.
 * Frontend gọi endpoint này để lấy imageUrl, sau đó điền vào
 * form tạo / sửa equipment mà không cần equipmentId sẵn.
 */
@RestController
@RequestMapping("/api/v1/equipments")
@RequiredArgsConstructor
public class CloudinaryController {

    private final CloudinaryService cloudinaryService;

    /**
     * POST /api/v1/equipments/upload-image
     * - Content-Type : multipart/form-data
     * - Form field   : "file" (image/*, tối đa 20 MB)
     * - Response     : { "imageUrl": "https://res.cloudinary.com/..." }
     */
    @PostMapping(value = "/upload-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, String>>> uploadImage(
            @RequestParam("file") MultipartFile file) {

        String imageUrl = cloudinaryService.uploadFile(file, "equipments");
        return ResponseEntity.ok(
                ApiResponse.ok(Map.of("imageUrl", imageUrl), "Image uploaded successfully.")
        );
    }
}
