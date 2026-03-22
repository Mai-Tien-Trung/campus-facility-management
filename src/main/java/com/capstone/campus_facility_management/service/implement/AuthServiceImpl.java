package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.dto.request.*;
import com.capstone.campus_facility_management.dto.response.AuthResponse;
import com.capstone.campus_facility_management.entity.PasswordResetToken;
import com.capstone.campus_facility_management.entity.RefreshToken;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.PasswordResetTokenRepository;
import com.capstone.campus_facility_management.repository.RefreshTokenRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.AuthService;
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

    // EmailService will be injected after implementing (avoid circular dependency)
    // private final EmailService emailService;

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

        user.setFullName(request.getFullName());
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        user.setMustChangePassword(false);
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

            String resetUrl = frontendUrl + "/reset-password?token=" + token;
            // emailService.sendPasswordResetLink(user.getEmail(), resetUrl);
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
    // HELPER
    // -------------------------------------------------------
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
                .build();
    }
}
