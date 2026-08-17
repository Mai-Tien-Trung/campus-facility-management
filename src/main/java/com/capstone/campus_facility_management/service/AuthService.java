package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.*;
import com.capstone.campus_facility_management.dto.response.AuthResponse;
import com.capstone.campus_facility_management.dto.response.UserResponse;

public interface AuthService {
    AuthResponse login(LoginRequest request);
    AuthResponse completeSetup(String currentUserEmail, CompleteSetupRequest request);
    AuthResponse refresh(String refreshToken);
    void logout(String currentUserEmail);
    void forgotPassword(ForgotPasswordRequest request);
    void resetPassword(ResetPasswordRequest request);

    // Profile self-service
    UserResponse getMe(String currentUserEmail);
    UserResponse updateMe(String currentUserEmail, UpdateProfileRequest request);
    void changePassword(String currentUserEmail, ChangePasswordRequest request);
    void selectAvatar(String currentUserEmail, SelectAvatarRequest request);
}
