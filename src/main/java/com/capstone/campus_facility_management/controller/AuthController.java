package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.*;
import com.capstone.campus_facility_management.dto.response.AuthResponse;
import com.capstone.campus_facility_management.service.AuthService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    @Value("${app.security.cookie-secure}")
    private boolean isCookieSecure;
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletResponse response) {

        AuthResponse auth = authService.login(request);

        // Set httpOnly cookies
        ResponseCookie accessCookie = ResponseCookie.from("accessToken", auth.getAccessToken())
                .httpOnly(true)
                .secure(isCookieSecure)        // đổi thành true khi deploy HTTPS
                .sameSite("None")      // None cho phép cross-origin request
                .maxAge(3600)         // 1 giờ
                .path("/")
                .build();

        ResponseCookie refreshCookie = ResponseCookie.from("refreshToken", auth.getRefreshToken())
                .httpOnly(true)
                .secure(isCookieSecure) // secure mode phụ thuộc vào việc bật cùng sameSite=None
                .sameSite("None")      // None cho phép cross-origin request
                .maxAge(604800)       // 7 ngày
                .path("/")
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, accessCookie.toString());
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.toString());

        // Vẫn trả body nhưng KHÔNG có token (chỉ có thông tin user)
        return ResponseEntity.ok(ApiResponse.ok(AuthResponse.builder()
                .scope(auth.getScope())
                .userId(auth.getUserId())
                .email(auth.getEmail())
                .fullName(auth.getFullName())
                .role(auth.getRole())
                .build(), "Login successful."));
    }

    @PatchMapping("/complete-setup")
    public ResponseEntity<ApiResponse<AuthResponse>> completeSetup(
            @AuthenticationPrincipal String email,
            @Valid @RequestBody CompleteSetupRequest request) {
        AuthResponse response = authService.completeSetup(email, request);
        return ResponseEntity.ok(ApiResponse.ok(response, "Account activated successfully."));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(
            @RequestBody Map<String, String> body) {
        AuthResponse response = authService.refresh(body.get("refreshToken"));
        return ResponseEntity.ok(ApiResponse.ok(response, "Token refreshed."));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<?>> logout(
            @AuthenticationPrincipal String email) {
        authService.logout(email);
        return ResponseEntity.ok(ApiResponse.ok("Logged out successfully."));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<?>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request) {
        authService.forgotPassword(request);
        return ResponseEntity.ok(ApiResponse.ok(
                "If this email is registered, you will receive reset instructions shortly."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<?>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.ok(
                "Password reset successfully. Please log in again."));
    }
    @GetMapping("/hash-test")
    public String hashTest() {
        return new BCryptPasswordEncoder().encode("Admin@123");
    }
}
