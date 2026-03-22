package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.*;
import com.capstone.campus_facility_management.dto.response.AuthResponse;

public interface AuthService {
    AuthResponse login(LoginRequest request);
    AuthResponse completeSetup(String currentUserEmail, CompleteSetupRequest request);
    AuthResponse refresh(String refreshToken);
    void logout(String currentUserEmail);
    void forgotPassword(ForgotPasswordRequest request);
    void resetPassword(ResetPasswordRequest request);
}
