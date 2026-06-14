package com.capstone.campus_facility_management.service;

import org.springframework.web.multipart.MultipartFile;

public interface SupabaseStorageService {

    /**
     * Upload file lên Supabase Storage.
     *
     * @param file   file cần upload (application/pdf)
     * @param bucket tên bucket (VD: "warranty-docs")
     * @param folder sub-folder trong bucket (VD: "equipment-skus")
     * @return public URL của file sau khi upload
     */
    String uploadFile(MultipartFile file, String bucket, String folder);

    /**
     * Xóa file khỏi Supabase Storage theo path.
     *
     * @param bucket tên bucket
     * @param path   đường dẫn file trong bucket (VD: "equipment-skus/uuid_bh.pdf")
     */
    void deleteFile(String bucket, String path);

    /**
     * Trích xuất storage path từ public URL Supabase.
     * VD: https://xxx.supabase.co/storage/v1/object/public/warranty-docs/equipment-skus/abc.pdf
     *     → "equipment-skus/abc.pdf"
     *
     * @param publicUrl URL đầy đủ
     * @param bucket    tên bucket
     * @return path trong bucket
     */
    String extractPathFromUrl(String publicUrl, String bucket);
}
