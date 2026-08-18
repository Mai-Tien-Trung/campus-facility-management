package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.CreateUserRequest;
import com.capstone.campus_facility_management.dto.response.ImportResultResponse;
import com.capstone.campus_facility_management.dto.response.UserResponse;
import com.capstone.campus_facility_management.service.AdminUserService;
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

    // Danh sách giảng viên cho màn quản trị: phân trang, tìm kiếm, lọc, sắp xếp
    @GetMapping("/page")
    public ResponseEntity<ApiResponse<Page<UserResponse>>> getUsersPage(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "all") String field,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) Boolean mustChangePassword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "fullName,asc") String sort) {
        Page<UserResponse> users = adminUserService.searchUsersPage(
                keyword, field, active, mustChangePassword, page, size, sort);
        return ResponseEntity.ok(ApiResponse.ok(users, "Users retrieved successfully."));
    }

    // Tạo 1 tài khoản giảng viên
    @PostMapping
    public ResponseEntity<ApiResponse<UserResponse>> createUser(
            @Valid @RequestBody CreateUserRequest request) {
        UserResponse user = adminUserService.createUser(request);
        return ResponseEntity.status(201)
                .body(ApiResponse.ok(user, "Account created. Notification email has been sent."));
    }

    // Import hàng loạt từ Excel
    @PostMapping("/import")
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
    public ResponseEntity<ApiResponse<UserResponse>> toggleActive(@PathVariable UUID id) {
        UserResponse user = adminUserService.toggleActive(id);
        String msg = user.isActive() ? "Account unlocked." : "Account locked.";
        return ResponseEntity.ok(ApiResponse.ok(user, msg));
    }

    // Admin reset mật khẩu về mặc định "1"
    @PatchMapping("/{id}/reset-password")
    public ResponseEntity<ApiResponse<UserResponse>> resetPassword(@PathVariable UUID id) {
        UserResponse user = adminUserService.resetPassword(id);
        return ResponseEntity.ok(ApiResponse.ok(user,
                "Password reset to default. Notification email has been sent."));
    }

    // Upload / thay thế avatar của user
    @PatchMapping(value = "/{id}/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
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
            headerStyle.setFont(font);

            // Header row
            Row header = sheet.createRow(0);
            Cell headerCell = header.createCell(0);
            headerCell.setCellValue("Email (@fe.edu.vn or @fpt.edu.vn)");
            headerCell.setCellStyle(headerStyle);

            // Dòng mẫu
            sheet.createRow(1).createCell(0).setCellValue("gv.example1@fe.edu.vn");
            sheet.createRow(2).createCell(0).setCellValue("gv.example2@fpt.edu.vn");

            // Auto-size cột A
            sheet.autoSizeColumn(0);

            Sheet guideSheet = workbook.createSheet("Huong dan");
            Row guideTitle = guideSheet.createRow(0);
            Cell guideTitleCell = guideTitle.createCell(0);
            guideTitleCell.setCellValue("Huong dan import tai khoan giang vien");
            guideTitleCell.setCellStyle(headerStyle);

            String[] guideLines = {
                    "1. Nhap email giang vien vao cot A cua sheet Users.",
                    "2. Moi dong la mot tai khoan.",
                    "3. Domain hop le: @fe.edu.vn hoac @fpt.edu.vn.",
                    "4. Khong doi ten sheet Users va khong xoa dong header.",
                    "5. Tai khoan moi tao se can giang vien thiet lap lan dau sau khi dang nhap."
            };
            for (int i = 0; i < guideLines.length; i++) {
                guideSheet.createRow(i + 2).createCell(0).setCellValue(guideLines[i]);
            }
            guideSheet.autoSizeColumn(0);

            workbook.write(response.getOutputStream());
        }
    }
}
