package com.capstone.campus_facility_management.dto;

import com.capstone.campus_facility_management.dto.response.AuthResponse;
import com.capstone.campus_facility_management.dto.response.UserResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SuperAdminJsonContractTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void userResponseUsesIsSuperAdminPropertyExpectedByFrontend() throws Exception {
        String json = objectMapper.writeValueAsString(
                UserResponse.builder().isSuperAdmin(true).build());

        assertTrue(json.contains("\"isSuperAdmin\":true"));
        assertFalse(json.contains("\"superAdmin\":"));
    }

    @Test
    void authResponseUsesIsSuperAdminPropertyExpectedByFrontend() throws Exception {
        String json = objectMapper.writeValueAsString(
                AuthResponse.builder().isSuperAdmin(true).build());

        assertTrue(json.contains("\"isSuperAdmin\":true"));
        assertFalse(json.contains("\"superAdmin\":"));
    }
}
