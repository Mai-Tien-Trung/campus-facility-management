package com.capstone.campus_facility_management.service;

import org.springframework.web.multipart.MultipartFile;

public interface CloudinaryService {

    /**
     * Upload file lên Cloudinary.
     *
     * @param file   file cần upload (image/*)
     * @param folder tên folder trên Cloudinary (VD: "equipments", "avatars")
     * @return secure_url của file sau khi upload
     */
    String uploadFile(MultipartFile file, String folder);

    /**
     * Xoá file khỏi Cloudinary theo publicId.
     *
     * @param publicId publicId của file trên Cloudinary
     *                 VD: "equipments/abc123" (phần sau /upload/vXXX/)
     */
    void deleteFile(String publicId);

    /**
     * Trích xuất publicId từ Cloudinary URL.
     * VD: https://res.cloudinary.com/demo/image/upload/v123/equipments/abc.png
     *     → "equipments/abc"
     *
     * @param url secure_url đầy đủ
     * @return publicId (không có extension)
     */
    String extractPublicId(String url);
}
