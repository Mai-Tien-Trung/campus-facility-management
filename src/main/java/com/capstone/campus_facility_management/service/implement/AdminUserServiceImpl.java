package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.dto.request.CreateUserRequest;
import com.capstone.campus_facility_management.dto.response.ImportResultResponse;
import com.capstone.campus_facility_management.dto.response.AdminUserSummaryResponse;
import com.capstone.campus_facility_management.dto.response.ImportResultResponse.ImportRowResult;
import com.capstone.campus_facility_management.dto.response.UserResponse;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.AdminUserService;
import com.capstone.campus_facility_management.service.CloudinaryService;
import com.capstone.campus_facility_management.service.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;


import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminUserServiceImpl implements AdminUserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final CloudinaryService cloudinaryService;
    private final EmailService emailService;

    @Value("${app.frontend.url}")
    private String frontendUrl;

    private static final String DEFAULT_PASSWORD = "1";
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[a-zA-Z0-9._%+\\-]+@(fe|fpt)\\.edu\\.vn$");
    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> STRING_SORT_FIELDS =
            Set.of("fullName", "email", "phoneNumber", "role");

    // -------------------------------------------------------
    // TẠO 1 TÀI KHOẢN
    // -------------------------------------------------------
    @Override
    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        String email = request.getEmail().trim().toLowerCase();
        String role = request.getRole() == null
                ? "user"
                : request.getRole().trim().toLowerCase(Locale.ROOT);

        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email " + email + " is already registered.");
        }

        User user = User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(DEFAULT_PASSWORD))
                .role(role)
                // Super Admin chính chỉ được cấp bằng migration/quản trị DB.
                // Tài khoản Admin tạo qua API luôn là Sub Admin.
                .isSuperAdmin(false)
                .isActive(true)
                .mustChangePassword(true)
                .build();

        userRepository.save(user);

        emailService.sendAccountCreated(email, loginUrl());

        log.info("Created user account: {}", email);
        return toResponse(user);
    }

    // -------------------------------------------------------
    // IMPORT TỪ EXCEL
    // -------------------------------------------------------
    @Override
    @Transactional
    public ImportResultResponse importFromExcel(MultipartFile file) throws IOException {
        List<ImportRowResult> skipped = new ArrayList<>();
        List<ImportRowResult> failed  = new ArrayList<>();
        int successCount = 0;
        int rowNumber    = 0;

        try (Workbook workbook = new XSSFWorkbook(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);

            for (Row row : sheet) {
                rowNumber++;

                // Bỏ qua row trống
                Cell cell = row.getCell(0);
                if (cell == null) continue;

                String email = getCellValue(cell).trim().toLowerCase();

                // Bỏ qua dòng trống
                if (email.isEmpty()) {
                    failed.add(ImportRowResult.builder()
                            .row(rowNumber).email("").reason("Email must not be empty").build());
                    continue;
                }

                // Bỏ qua header row (nếu có). Template có thể ghi "Email (...)".
                if (rowNumber == 1 && email.toLowerCase().startsWith("email")) continue;

                // Validate domain
                if (!EMAIL_PATTERN.matcher(email).matches()) {
                    failed.add(ImportRowResult.builder()
                            .row(rowNumber).email(email)
                            .reason("Invalid domain. Must be @fe.edu.vn or @fpt.edu.vn").build());
                    continue;
                }

                // Email đã tồn tại → skip (không phải lỗi)
                if (userRepository.existsByEmail(email)) {
                    skipped.add(ImportRowResult.builder()
                            .row(rowNumber).email(email)
                            .reason("Email already exists — skipped").build());
                    continue;
                }

                // Tạo tài khoản mới
                User user = User.builder()
                        .email(email)
                        .passwordHash(passwordEncoder.encode(DEFAULT_PASSWORD))
                        .role("user")
                        .isActive(true)
                        .mustChangePassword(true)
                        .build();
                userRepository.save(user);

                emailService.sendAccountCreated(email, loginUrl());

                successCount++;
                log.info("Imported user: {}", email);
            }
        }

        log.info("[Import] Gửi email xác thực cho {} / {} tài khoản thành công (async)",
                successCount, rowNumber);

        return ImportResultResponse.builder()
                .totalRows(rowNumber)
                .successCount(successCount)
                .skippedCount(skipped.size())
                .failedCount(failed.size())
                .skipped(skipped)
                .failed(failed)
                .build();
    }

    // -------------------------------------------------------
    // LẤY DANH SÁCH GIẢNG VIÊN
    // -------------------------------------------------------
    @Override
    public List<UserResponse> getAllUsers() {
        return userRepository.findAll().stream()
                .filter(u -> "user".equalsIgnoreCase(u.getRole()))
                .map(this::toResponse)
                .toList();
    }

    @Override
    public AdminUserSummaryResponse getSummary() {
        List<User> accounts = userRepository.findAll();
        return AdminUserSummaryResponse.builder()
                .totalAccounts(accounts.size())
                .userCount(accounts.stream().filter(u -> "user".equalsIgnoreCase(u.getRole())).count())
                .adminCount(accounts.stream().filter(u -> "admin".equalsIgnoreCase(u.getRole())).count())
                .pendingSetupCount(accounts.stream().filter(User::isMustChangePassword).count())
                .activeCount(accounts.stream().filter(User::isActive).count())
                .lockedCount(accounts.stream().filter(u -> !u.isActive()).count())
                .build();
    }

    @Override
    public Page<UserResponse> searchUsersPage(
            String keyword,
            String field,
            Boolean active,
            Boolean mustChangePassword,
            String role,
            int page,
            int size,
            String sort) {
        validatePage(page, size);

        String normalizedField = normalizeSearchField(field);
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        String normalizedRole = normalizeRoleFilter(role);
        Pageable pageable = PageRequest.of(page, size, parseSort(sort));

        return userRepository.searchUsersPage(
                        normalizedKeyword,
                        normalizedField,
                        active,
                        mustChangePassword,
                        normalizedRole,
                        pageable)
                .map(this::toResponse);
    }

    @Override
    public List<UserResponse> searchUsers(String keyword) {
        return userRepository.searchActiveUsers(keyword == null ? "" : keyword.trim())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // -------------------------------------------------------
    // KHOÁ / MỞ KHOÁ TÀI KHOẢN
    // -------------------------------------------------------
    @Override
    @Transactional
    public UserResponse toggleActive(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        if (user.isActive()
                && user.isSuperAdmin()
                && userRepository.countByRoleIgnoreCaseAndIsSuperAdminTrueAndIsActiveTrue("admin") <= 1) {
            throw new BadRequestException("Cannot lock the last active Super Admin.");
        }

        user.setActive(!user.isActive());
        userRepository.save(user);

        log.info("Toggled active for user {}: {}", user.getEmail(), user.isActive());
        return toResponse(user);
    }

    // -------------------------------------------------------
    // RESET MẬT KHẨU VỀ MẶC ĐỊNH
    // -------------------------------------------------------
    @Override
    @Transactional
    public UserResponse resetPassword(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        user.setPasswordHash(passwordEncoder.encode(DEFAULT_PASSWORD));
        user.setMustChangePassword(true);
        userRepository.save(user);

        emailService.sendPasswordResetByAdmin(user.getEmail(), loginUrl());

        log.info("Reset password for user: {}", user.getEmail());
        return toResponse(user);
    }

    // -------------------------------------------------------
    // UPLOAD AVATAR
    // -------------------------------------------------------
    @Override
    @Transactional
    public UserResponse uploadAvatar(UUID userId, MultipartFile file) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        // Xoá avatar cũ khỏi Cloudinary nếu có
        String oldUrl = user.getAvatarUrl();
        if (oldUrl != null && !oldUrl.isBlank()) {
            String oldPublicId = cloudinaryService.extractPublicId(oldUrl);
            cloudinaryService.deleteFile(oldPublicId);
        }

        // Upload avatar mới vào folder "avatars"
        String newUrl = cloudinaryService.uploadFile(file, "avatars");
        user.setAvatarUrl(newUrl);
        userRepository.save(user);

        log.info("Updated avatar for user [{}]: {}", user.getEmail(), newUrl);
        return toResponse(user);
    }

    // -------------------------------------------------------
    // HELPER
    // -------------------------------------------------------
    private String loginUrl() {
        return frontendUrl.replaceAll("/+$", "") + "/auth/login";
    }

    private UserResponse toResponse(User user) {
        return UserResponse.builder()
                .id(user.getId().toString())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .avatarUrl(user.getAvatarUrl())
                .phoneNumber(user.getPhoneNumber())
                .role(user.getRole())
                .isSuperAdmin(user.isSuperAdmin())
                .isActive(user.isActive())
                .mustChangePassword(user.isMustChangePassword())
                .createdAt(user.getCreatedAt())
                .credibilityTokens(user.getCredibilityTokens())
                .build();
    }

    private String getCellValue(Cell cell) {
        if (cell == null) return "";
        return switch (cell.getCellType()) {
            case STRING  -> cell.getStringCellValue();
            case NUMERIC -> String.valueOf((long) cell.getNumericCellValue());
            default      -> "";
        };
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new BadRequestException("page must be greater than or equal to 0.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
    }

    private String normalizeSearchField(String field) {
        String value = field == null ? "all" : field.trim();
        if (value.isBlank()) {
            return "all";
        }

        return switch (value.toLowerCase(Locale.ROOT)) {
            case "all" -> "all";
            case "name", "fullname", "full_name" -> "fullName";
            case "mail", "email" -> "email";
            case "phone", "phonenumber", "phone_number" -> "phoneNumber";
            default -> throw new BadRequestException(
                    "field must be one of: all, fullName, email, phoneNumber.");
        };
    }

    private String normalizeRoleFilter(String role) {
        if (role == null || role.isBlank() || "all".equalsIgnoreCase(role)) {
            return null;
        }
        if ("user".equalsIgnoreCase(role)) return "user";
        if ("admin".equalsIgnoreCase(role)) return "admin";
        throw new BadRequestException("role must be USER or ADMIN.");
    }

    private Sort parseSort(String value) {
        String sortValue = value == null || value.isBlank() ? "fullName,asc" : value.trim();
        String[] parts = sortValue.split(",", -1);
        if (parts.length > 2 || parts[0].isBlank()) {
            throw new BadRequestException("sort must use field,direction format.");
        }

        Sort.Direction direction = Sort.Direction.ASC;
        if (parts.length == 2) {
            if (!parts[1].equalsIgnoreCase("asc") && !parts[1].equalsIgnoreCase("desc")) {
                throw new BadRequestException("sort direction must be asc or desc.");
            }
            direction = Sort.Direction.fromString(parts[1]);
        }

        String property = normalizeSortField(parts[0]);
        Sort.Order order = new Sort.Order(direction, property).nullsLast();
        if (STRING_SORT_FIELDS.contains(property)) {
            order = order.ignoreCase();
        }
        return Sort.by(order);
    }

    private String normalizeSortField(String field) {
        String value = field == null ? "" : field.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "name", "fullname", "full_name" -> "fullName";
            case "mail", "email" -> "email";
            case "phone", "phonenumber", "phone_number" -> "phoneNumber";
            case "role" -> "role";
            case "active", "isactive", "is_active" -> "isActive";
            case "createdat", "created_at" -> "createdAt";
            default -> throw new BadRequestException(
                    "sort field must be one of: fullName, email, phoneNumber, role, active, createdAt.");
        };
    }
}
