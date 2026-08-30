package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.CreateUserRequest;
import com.capstone.campus_facility_management.dto.response.ImportResultResponse;
import com.capstone.campus_facility_management.dto.response.AdminUserSummaryResponse;
import com.capstone.campus_facility_management.dto.response.UserResponse;
import com.capstone.campus_facility_management.service.AdminUserService;
import com.capstone.campus_facility_management.utils.ExcelTemplateGuideBuilder;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final AdminUserService adminUserService;

    // Lấy danh sách tất cả giảng viên; hỗ trợ tìm kiếm theo tên/email qua keyword
    @GetMapping
    public ResponseEntity<ApiResponse<List<UserResponse>>> getAllUsers(
            @RequestParam(required = false) String keyword) {
        List<UserResponse> users = (keyword != null && !keyword.isBlank())
                ? adminUserService.searchUsers(keyword)
                : adminUserService.getAllUsers();
        return ResponseEntity.ok(ApiResponse.ok(users, "Users retrieved successfully."));
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<AdminUserSummaryResponse>> getSummary() {
        return ResponseEntity.ok(ApiResponse.ok(
                adminUserService.getSummary(), "Account summary retrieved successfully."));
    }

    // Danh sách giảng viên cho màn quản trị: phân trang, tìm kiếm, lọc, sắp xếp
    @GetMapping("/page")
    public ResponseEntity<ApiResponse<Page<UserResponse>>> getUsersPage(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "all") String field,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) Boolean mustChangePassword,
            @RequestParam(required = false) String role,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "fullName,asc") String sort) {
        Page<UserResponse> users = adminUserService.searchUsersPage(
                keyword, field, active, mustChangePassword, role, page, size, sort);
        return ResponseEntity.ok(ApiResponse.ok(users, "Users retrieved successfully."));
    }

    // Tạo 1 tài khoản giảng viên
    @PostMapping
    @PreAuthorize("@adminAccountPermission.isSuperAdmin(authentication)")
    public ResponseEntity<ApiResponse<UserResponse>> createUser(
            @Valid @RequestBody CreateUserRequest request) {
        UserResponse user = adminUserService.createUser(request);
        return ResponseEntity.status(201)
                .body(ApiResponse.ok(user, "Account created. Notification email has been sent."));
    }

    // Import hàng loạt từ Excel
    @PostMapping("/import")
    @PreAuthorize("@adminAccountPermission.isSuperAdmin(authentication)")
    public ResponseEntity<ApiResponse<ImportResultResponse>> importFromExcel(
            @RequestParam("file") MultipartFile file) throws IOException {

        if (file.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.fail("File must not be empty."));
        }

        String filename = file.getOriginalFilename();
        if (filename == null || !filename.endsWith(".xlsx")) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.fail("Only .xlsx files are supported."));
        }

        ImportResultResponse result = adminUserService.importFromExcel(file);
        return ResponseEntity.ok(ApiResponse.ok(result,
                "Import completed. " + result.getSuccessCount() + " accounts created, "
                        + result.getSkippedCount() + " skipped, "
                        + result.getFailedCount() + " failed."));
    }

    // Khoá / mở khoá tài khoản
    @PatchMapping("/{id}/toggle-active")
    @PreAuthorize("@adminAccountPermission.isSuperAdmin(authentication)")
    public ResponseEntity<ApiResponse<UserResponse>> toggleActive(@PathVariable UUID id) {
        UserResponse user = adminUserService.toggleActive(id);
        String msg = user.isActive() ? "Account unlocked." : "Account locked.";
        return ResponseEntity.ok(ApiResponse.ok(user, msg));
    }

    // Admin reset mật khẩu về mặc định "1"
    @PatchMapping("/{id}/reset-password")
    @PreAuthorize("@adminAccountPermission.isSuperAdmin(authentication)")
    public ResponseEntity<ApiResponse<UserResponse>> resetPassword(@PathVariable UUID id) {
        UserResponse user = adminUserService.resetPassword(id);
        return ResponseEntity.ok(ApiResponse.ok(user,
                "Password reset to default. Notification email has been sent."));
    }

    // Upload / thay thế avatar của user
    @PatchMapping(value = "/{id}/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@adminAccountPermission.isSuperAdmin(authentication)")
    public ResponseEntity<ApiResponse<UserResponse>> uploadAvatar(
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file) {
        UserResponse user = adminUserService.uploadAvatar(id, file);
        return ResponseEntity.ok(ApiResponse.ok(user, "Avatar updated successfully."));
    }

    @GetMapping("/template")
    public void downloadTemplate(HttpServletResponse response) throws IOException {
        response.setContentType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader(
                "Content-Disposition", "attachment; filename=import_users_template.xlsx");

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Users");

            // Style cho header
            CellStyle headerStyle = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            font.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(font);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setBorderBottom(BorderStyle.THIN);
            headerStyle.setBorderTop(BorderStyle.THIN);
            headerStyle.setBorderLeft(BorderStyle.THIN);
            headerStyle.setBorderRight(BorderStyle.THIN);

            // Header row
            Row header = sheet.createRow(0);
            Cell headerCell = header.createCell(0);
            headerCell.setCellValue("Email * (@fe.edu.vn hoặc @fpt.edu.vn)");
            headerCell.setCellStyle(headerStyle);

            // Dòng mẫu
            sheet.createRow(1).createCell(0).setCellValue("gv.example1@fe.edu.vn");
            sheet.createRow(2).createCell(0).setCellValue("gv.example2@fpt.edu.vn");

            // Auto-size cột A
            sheet.autoSizeColumn(0);

            String[][] guideRows = {
                    {"Quy ước dấu *", "Chỉ các cột có dấu * mới bắt buộc phải điền."},
                    {"Dữ liệu cần nhập", "Nhập email giảng viên vào cột A của sheet Users."},
                    {"Mỗi dòng", "Mỗi dòng tương ứng với một tài khoản."},
                    {"Domain hợp lệ", "Chỉ chấp nhận @fe.edu.vn hoặc @fpt.edu.vn."},
                    {"Cấu trúc file", "Không đổi tên sheet Users và không xoá dòng tiêu đề."},
                    {"Sau khi import", "Tài khoản mới tạo sẽ cần giảng viên thiết lập lần đầu sau khi đăng nhập."}
            };
            ExcelTemplateGuideBuilder.createGuideSheet(
                    workbook,
                    "Hướng dẫn import tài khoản giảng viên",
                    guideRows);

            workbook.write(response.getOutputStream());
        }
    }
}
