package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.dto.request.*;
import com.capstone.campus_facility_management.dto.response.AuthResponse;
import com.capstone.campus_facility_management.dto.response.UserResponse;
import com.capstone.campus_facility_management.entity.*;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.PasswordResetTokenRepository;
import com.capstone.campus_facility_management.repository.RefreshTokenRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.AuthService;
import com.capstone.campus_facility_management.service.EmailService;
import com.capstone.campus_facility_management.utils.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final EmailService emailService;

    @Value("${app.frontend.url:http://localhost:3000}")
    private String frontendUrl;

    // -------------------------------------------------------
    // LOGIN
    // -------------------------------------------------------
    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new BadRequestException("Incorrect email or password."));

        if (!user.isActive()) {
            throw new BadRequestException("Your account has been deactivated.");
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Incorrect email or password.");
        }

        // First login — return onboarding token only
        if (user.isMustChangePassword()) {
            String accessToken = jwtUtil.generateAccessToken(
                    user.getId(), user.getEmail(), user.getRole(), "onboarding");
            return AuthResponse.builder()
                    .accessToken(accessToken)
                    .scope("onboarding")
                    .userId(user.getId().toString())
                    .email(user.getEmail())
                    .role(user.getRole())
                    .isSuperAdmin(user.isSuperAdmin())
                    .build();
        }

        // Normal login — return access + refresh token
        return buildFullAuthResponse(user);
    }

    // -------------------------------------------------------
    // COMPLETE SETUP (first login)
    // -------------------------------------------------------
    @Override
    @Transactional
    public AuthResponse completeSetup(String currentUserEmail, CompleteSetupRequest request) {
        User user = userRepository.findByEmail(currentUserEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Confirm password does not match.");
        }

        if (passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
            throw new BadRequestException("New password must not be the same as the default password.");
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        user.setMustChangePassword(false);

        // Revoke all existing refresh tokens to force use of new token
        refreshTokenRepository.revokeAllByUserId(user.getId());

        // Gán default avatar theo giới tính nếu được gửi lên lúc setup
        if (request.getGender() != null) {
            String avatarUrl = request.getGender() == SelectAvatarRequest.Gender.MALE
                    ? AVATAR_MALE
                    : AVATAR_FEMALE;
            user.setAvatarUrl(avatarUrl);
        }

        userRepository.save(user);

        return buildFullAuthResponse(user);
    }

    // -------------------------------------------------------
    // REFRESH TOKEN
    // -------------------------------------------------------
    @Override
    @Transactional
    public AuthResponse refresh(String tokenStr) {
        RefreshToken refreshToken = refreshTokenRepository.findByToken(tokenStr)
                .orElseThrow(() -> new BadRequestException("Refresh token is invalid or expired."));

        if (!refreshToken.isValid()) {
            throw new BadRequestException("Refresh token is invalid or expired. Please log in again.");
        }

        // Revoke old refresh token (rotation)
        refreshToken.setRevokedAt(OffsetDateTime.now());
        refreshTokenRepository.save(refreshToken);

        User user = refreshToken.getUser();
        return buildFullAuthResponse(user);
    }

    // -------------------------------------------------------
    // LOGOUT
    // -------------------------------------------------------
    @Override
    @Transactional
    public void logout(String currentUserEmail) {
        userRepository.findByEmail(currentUserEmail).ifPresent(user ->
                refreshTokenRepository.revokeAllByUserId(user.getId())
        );
    }

    // -------------------------------------------------------
    // FORGOT PASSWORD
    // -------------------------------------------------------
    @Override
    @Transactional
    public void forgotPassword(ForgotPasswordRequest request) {
        // Always return success — do not reveal if email exists
        userRepository.findByEmail(request.getEmail()).ifPresent(user -> {
            String token = UUID.randomUUID().toString();
            PasswordResetToken resetToken = PasswordResetToken.builder()
                    .user(user)
                    .token(token)
                    .expiredAt(OffsetDateTime.now().plusMinutes(15))
                    .build();
            passwordResetTokenRepository.save(resetToken);

            String resetUrl = frontendUrl + "/auth/reset-password?token=" + token;
            emailService.sendPasswordResetLink(user.getEmail(), resetUrl);
        });
    }

    // -------------------------------------------------------
    // RESET PASSWORD
    // -------------------------------------------------------
    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        PasswordResetToken resetToken = passwordResetTokenRepository
                .findByToken(request.getToken())
                .orElseThrow(() -> new BadRequestException("Reset link is invalid or has expired."));

        if (!resetToken.isValid()) {
            throw new BadRequestException("Reset link is invalid or has expired.");
        }

        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Confirm password does not match.");
        }

        User user = resetToken.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        resetToken.setUsedAt(OffsetDateTime.now());
        passwordResetTokenRepository.save(resetToken);
    }

    // -------------------------------------------------------
    // GET ME
    // -------------------------------------------------------
    @Override
    public UserResponse getMe(String currentUserEmail) {
        User user = userRepository.findByEmail(currentUserEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        return toUserResponse(user);
    }

    @Override
    @Transactional
    public UserResponse updateMe(String currentUserEmail, UpdateProfileRequest request) {
        User user = userRepository.findByEmail(currentUserEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        if (request.getFullName() != null) {
            user.setFullName(normalizeNullable(request.getFullName()));
        }
        if (request.getPhoneNumber() != null) {
            user.setPhoneNumber(normalizeNullable(request.getPhoneNumber()));
        }

        userRepository.save(user);
        return toUserResponse(user);
    }

    // -------------------------------------------------------
    // CHANGE PASSWORD (self-service)
    // -------------------------------------------------------
    @Override
    @Transactional
    public void changePassword(String currentUserEmail, ChangePasswordRequest request) {
        User user = userRepository.findByEmail(currentUserEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect.");
        }

        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Confirm password does not match.");
        }

        if (passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
            throw new BadRequestException("New password must be different from the current password.");
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
    }

    // -------------------------------------------------------
    // SELECT AVATAR BY GENDER (self-service)
    // -------------------------------------------------------
    // Avatar tĩnh phục vụ từ src/main/resources/static/avatars/
    // Spring Boot tự serve tại: <base-url>/avatars/default_male.png
    private static final String AVATAR_MALE   = "/avatars/default_male.png";
    private static final String AVATAR_FEMALE = "/avatars/default_female.png";

    @Override
    @Transactional
    public void selectAvatar(String currentUserEmail, SelectAvatarRequest request) {
        User user = userRepository.findByEmail(currentUserEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        String avatarUrl = request.getGender() == SelectAvatarRequest.Gender.MALE
                ? AVATAR_MALE
                : AVATAR_FEMALE;

        user.setAvatarUrl(avatarUrl);
        userRepository.save(user);
    }

    // -------------------------------------------------------
    // HELPER
    // -------------------------------------------------------
    private UserResponse toUserResponse(User user) {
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

    private AuthResponse buildFullAuthResponse(User user) {
        String accessToken = jwtUtil.generateAccessToken(
                user.getId(), user.getEmail(), user.getRole(), "full");

        String refreshTokenStr = jwtUtil.generateRefreshToken(user.getId());
        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .token(refreshTokenStr)
                .expiredAt(OffsetDateTime.now().plusDays(7))
                .build();
        refreshTokenRepository.save(refreshToken);

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshTokenStr)
                .scope("full")
                .userId(user.getId().toString())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .role(user.getRole())
                .isSuperAdmin(user.isSuperAdmin())
                .build();
    }

    private String normalizeNullable(String value) {
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
