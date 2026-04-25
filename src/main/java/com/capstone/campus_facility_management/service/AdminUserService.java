package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.CreateUserRequest;
import com.capstone.campus_facility_management.dto.response.ImportResultResponse;
import com.capstone.campus_facility_management.dto.response.UserResponse;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

public interface AdminUserService {
    UserResponse createUser(CreateUserRequest request);

    ImportResultResponse importFromExcel(MultipartFile file) throws IOException;

    List<UserResponse> getAllUsers();

    UserResponse toggleActive(UUID userId);

    UserResponse resetPassword(UUID userId);

    /**
     * Upload / thay thế avatar của user.
     * Ảnh cũ sẽ bị xoá khỏi Cloudinary tự động.
     *
     * @param userId UUID của user
     * @param file   file ảnh (image/*, tối đa 5 MB)
     * @return UserResponse với avatarUrl mới
     */
    UserResponse uploadAvatar(UUID userId, MultipartFile file);
}