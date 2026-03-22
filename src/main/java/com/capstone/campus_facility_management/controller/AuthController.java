package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.*;
import com.capstone.campus_facility_management.dto.response.AuthResponse;
import com.capstone.campus_facility_management.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        String message = "onboarding".equals(response.getScope())
                ? "Please change your password and update your profile."
                : "Login successful.";
        return ResponseEntity.ok(ApiResponse.ok(response, message));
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
