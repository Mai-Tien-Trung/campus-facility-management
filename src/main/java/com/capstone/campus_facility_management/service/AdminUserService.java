package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.CreateUserRequest;
import com.capstone.campus_facility_management.dto.response.ImportResultResponse;
import com.capstone.campus_facility_management.dto.response.AdminUserSummaryResponse;
import com.capstone.campus_facility_management.dto.response.UserResponse;
import org.springframework.data.domain.Page;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

public interface AdminUserService {
    UserResponse createUser(CreateUserRequest request);

    ImportResultResponse importFromExcel(MultipartFile file) throws IOException;

    List<UserResponse> getAllUsers();

    AdminUserSummaryResponse getSummary();

    /**
     * Danh sách giảng viên cho màn quản trị: phân trang, tìm kiếm, lọc và sort.
     *
     * @param keyword từ khoá tìm kiếm
     * @param field all | fullName | email | phoneNumber
     * @param active null = tất cả, true = đang hoạt động, false = đã khoá
     * @param mustChangePassword null = tất cả, true = chưa thiết lập, false = đã thiết lập
     * @param page trang bắt đầu từ 0
     * @param size số dòng mỗi trang
     * @param sort dạng field,direction. Ví dụ: fullName,asc
     */
    Page<UserResponse> searchUsersPage(
            String keyword,
            String field,
            Boolean active,
            Boolean mustChangePassword,
            String role,
            int page,
            int size,
            String sort);

    /**
     * Tìm kiếm giảng viên đang hoạt động theo tên, email hoặc số điện thoại.
     *
     * @param keyword từ khoá tìm kiếm (null hoặc blank = trả về tối đa 10 kết quả đầu)
     * @return danh sách tối đa 10 giảng viên khớp
     */
    List<UserResponse> searchUsers(String keyword);

    UserResponse toggleActive(UUID userId);

    UserResponse resetPassword(UUID userId);

    /**
     * Upload / thay thế avatar của user.
     * Ảnh cũ sẽ bị xoá khỏi Cloudinary tự động.
     *
     * @param userId UUID của user
     * @param file   file ảnh (image/*, tối đa 20 MB)
     * @return UserResponse với avatarUrl mới
     */
    UserResponse uploadAvatar(UUID userId, MultipartFile file);
}
