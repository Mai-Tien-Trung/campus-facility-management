package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.service.SupabaseStorageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.IOException;
import java.util.UUID;

@Service
@Slf4j
public class SupabaseStorageServiceImpl implements SupabaseStorageService {

    private final WebClient webClient;
    private final String supabaseUrl;

    public SupabaseStorageServiceImpl(
            WebClient.Builder webClientBuilder,
            @Value("${supabase.url}") String supabaseUrl,
            @Value("${supabase.service-key}") String serviceKey) {
        // Chuẩn hóa supabaseUrl: loại bỏ trailing slash và suffix '/rest/v1' nếu có
        String normalizedUrl = supabaseUrl.trim();
        if (normalizedUrl.endsWith("/")) {
            normalizedUrl = normalizedUrl.substring(0, normalizedUrl.length() - 1);
        }
        if (normalizedUrl.endsWith("/rest/v1")) {
            normalizedUrl = normalizedUrl.substring(0, normalizedUrl.length() - "/rest/v1".length());
        }
        this.supabaseUrl = normalizedUrl;
        this.webClient   = webClientBuilder
                .baseUrl(this.supabaseUrl + "/storage/v1")
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + serviceKey)
                .defaultHeader("apikey", serviceKey)
                .build();
    }

    @Override
    public String uploadFile(MultipartFile file, String bucket, String folder) {
        validateFile(file);
        try {
            // Tạo tên file unique: uuid_tên-gốc.pdf
            String originalName = file.getOriginalFilename() != null
                    ? file.getOriginalFilename().replaceAll("[^a-zA-Z0-9._-]", "_")
                    : "file.pdf";
            String path = folder + "/" + UUID.randomUUID() + "_" + originalName;

            byte[] bytes = file.getBytes();

            // PUT /object/{bucket}/{path}
            webClient.put()
                    .uri("/object/{bucket}/{path}", bucket, path)
                    .contentType(MediaType.APPLICATION_PDF)
                    .contentLength(bytes.length)
                    .body(BodyInserters.fromResource(new ByteArrayResource(bytes)))
                    .retrieve()
                    .toBodilessEntity()
                    .block();

            // Tạo public URL
            String publicUrl = supabaseUrl
                    + "/storage/v1/object/public/" + bucket + "/" + path;
            log.info("Supabase upload success: {}", publicUrl);
            return publicUrl;

        } catch (IOException e) {
            log.error("Supabase upload failed", e);
            throw new RuntimeException("Upload file bảo hành thất bại: " + e.getMessage(), e);
        }
    }

    @Override
    public void deleteFile(String bucket, String path) {
        if (path == null || path.isBlank()) return;
        try {
            // DELETE /object/{bucket}/{path}
            webClient.delete()
                    .uri("/object/{bucket}/{path}", bucket, path)
                    .retrieve()
                    .toBodilessEntity()
                    .block();
            log.info("Supabase delete success: {}/{}", bucket, path);
        } catch (Exception e) {
            // Không throw — xóa thất bại không chặn business logic
            log.warn("Supabase delete failed for {}/{}: {}", bucket, path, e.getMessage());
        }
    }

    @Override
    public String extractPathFromUrl(String publicUrl, String bucket) {
        if (publicUrl == null || publicUrl.isBlank()) return null;
        try {
            // URL pattern: .../storage/v1/object/public/{bucket}/{path}
            String marker = "/object/public/" + bucket + "/";
            int idx = publicUrl.indexOf(marker);
            if (idx < 0) return null;
            return publicUrl.substring(idx + marker.length());
        } catch (Exception e) {
            log.warn("Cannot extract path from Supabase URL: {}", publicUrl);
            return null;
        }
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File không được để trống.");
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.equals("application/pdf")) {
            throw new IllegalArgumentException("Chỉ chấp nhận file PDF (application/pdf).");
        }
        if (file.getSize() > 10L * 1024 * 1024) {
            throw new IllegalArgumentException("Kích thước file không được vượt quá 10 MB.");
        }
    }
}
