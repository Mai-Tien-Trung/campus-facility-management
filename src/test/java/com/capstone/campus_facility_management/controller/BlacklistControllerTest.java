package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.dto.request.blacklist.BlacklistUserRequest;
import com.capstone.campus_facility_management.dto.request.blacklist.WarnBlacklistRequest;
import com.capstone.campus_facility_management.dto.response.blacklist.BlacklistResponse;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.service.UserBlacklistService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link BlacklistController}.
 *
 * <p>Covers every endpoint, the success and failure branches, and the
 * admin-id flow from the JWT attribute. Spring Security annotations
 * (e.g. {@code @PreAuthorize}) are not exercised here — they are wired
 * in via the security filter chain and are validated at integration time.</p>
 */
@ExtendWith(MockitoExtension.class)
class BlacklistControllerTest {

    @Mock private UserBlacklistService blacklistService;
    @Mock private HttpServletRequest httpRequest;

    private BlacklistController controller;

    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        controller = new BlacklistController(blacklistService);
    }

    private BlacklistResponse sampleBlacklist(Boolean permanent, OffsetDateTime expiresAt) {
        return BlacklistResponse.builder()
                .id(UUID.randomUUID())
                .userId(USER_ID)
                .userEmail("u@x")
                .userFullName("U")
                .reason("test")
                .blacklistedBy(ADMIN_ID)
                .expiresAt(expiresAt)
                .isPermanent(permanent != null && permanent)
                .isBlacklisted(true)
                .createdAt(OffsetDateTime.now(ZoneOffset.UTC))
                .build();
    }

    // ─── GET /api/v1/admin/blacklist ─────────────────────────────────────────

    @Test
    void getAllBlacklistedUsers_returnsList() {
        when(blacklistService.getAllBlacklistedUsers())
                .thenReturn(List.of(sampleBlacklist(true, null), sampleBlacklist(false, OffsetDateTime.now().plusDays(7))));

        ResponseEntity<ApiResponse<List<BlacklistResponse>>> resp = controller.getAllBlacklistedUsers();

        assertEquals(200, resp.getStatusCode().value());
        assertNotNull(resp.getBody());
        assertEquals(2, resp.getBody().getData().size());
        assertEquals("Blacklisted users retrieved successfully.", resp.getBody().getMessage());
    }

    @Test
    void getAllBlacklistedUsers_emptyList_returnsEmpty() {
        when(blacklistService.getAllBlacklistedUsers()).thenReturn(List.of());
        ResponseEntity<ApiResponse<List<BlacklistResponse>>> resp = controller.getAllBlacklistedUsers();
        assertEquals(0, resp.getBody().getData().size());
    }

    // ─── POST /api/v1/admin/blacklist/{userId} ────────────────────────────────

    @Test
    void blacklistUser_pullsAdminIdFromJwtAttribute() {
        BlacklistUserRequest body = BlacklistUserRequest.builder()
                .reason("Violation")
                .isPermanent(false)
                .expiresAt(OffsetDateTime.now(ZoneOffset.UTC).plusDays(7))
                .build();
        when(httpRequest.getAttribute("jwt_user_id")).thenReturn(ADMIN_ID);
        when(blacklistService.blacklistUser(eq(USER_ID), eq(ADMIN_ID), eq("Violation"), any()))
                .thenReturn(sampleBlacklist(false, body.getExpiresAt()));

        ResponseEntity<ApiResponse<BlacklistResponse>> resp =
                controller.blacklistUser(USER_ID, body, httpRequest);

        assertEquals(200, resp.getStatusCode().value());
        assertNotNull(resp.getBody().getData());
        assertEquals("User blacklisted successfully.", resp.getBody().getMessage());
        verify(blacklistService, times(1)).blacklistUser(eq(USER_ID), eq(ADMIN_ID), eq("Violation"), any());
    }

    @Test
    void blacklistUser_serviceAlreadyBlacklisted_throws() {
        BlacklistUserRequest body = BlacklistUserRequest.builder().reason("r").build();
        when(httpRequest.getAttribute("jwt_user_id")).thenReturn(ADMIN_ID);
        when(blacklistService.blacklistUser(any(), any(), any(), any()))
                .thenThrow(new BadRequestException("User is already blacklisted"));

        assertThrows(BadRequestException.class,
                () -> controller.blacklistUser(USER_ID, body, httpRequest));
    }

    // ─── DELETE /api/v1/admin/blacklist/{userId} ──────────────────────────────

    @Test
    void unblacklistUser_returnsOk() {
        ResponseEntity<ApiResponse<Void>> resp = controller.unblacklistUser(USER_ID);
        assertEquals(200, resp.getStatusCode().value());
        assertNull(resp.getBody().getData());
        assertEquals("User unblacklisted successfully.", resp.getBody().getMessage());
        verify(blacklistService, times(1)).unblacklistUser(USER_ID);
    }

    @Test
    void unblacklistUser_notFound_throws() {
        org.mockito.Mockito.doThrow(new ResourceNotFoundException("nope"))
                .when(blacklistService).unblacklistUser(USER_ID);
        assertThrows(ResourceNotFoundException.class, () -> controller.unblacklistUser(USER_ID));
    }

    // ─── GET /api/v1/admin/blacklist/{userId} ─────────────────────────────────

    @Test
    void getBlacklistStatus_returnsResponse() {
        when(blacklistService.getBlacklistStatus(USER_ID))
                .thenReturn(sampleBlacklist(true, null));

        ResponseEntity<ApiResponse<BlacklistResponse>> resp = controller.getBlacklistStatus(USER_ID);

        assertEquals(200, resp.getStatusCode().value());
        assertEquals(true, resp.getBody().getData().getIsBlacklisted());
        assertEquals("Blacklist status retrieved successfully.", resp.getBody().getMessage());
    }

    @Test
    void getBlacklistStatus_notBlacklisted_returnsFalse() {
        BlacklistResponse notBL = BlacklistResponse.builder()
                .userId(USER_ID).isBlacklisted(false).build();
        when(blacklistService.getBlacklistStatus(USER_ID)).thenReturn(notBL);

        ResponseEntity<ApiResponse<BlacklistResponse>> resp = controller.getBlacklistStatus(USER_ID);

        assertEquals(false, resp.getBody().getData().getIsBlacklisted());
    }

    // ─── POST /api/v1/admin/blacklist/{userId}/warn ───────────────────────────

    @Test
    void warnBlacklistedUser_returnsSentToEmail() {
        WarnBlacklistRequest body = WarnBlacklistRequest.builder().message("Please review").build();
        when(blacklistService.sendWarningEmail(USER_ID, "Please review")).thenReturn("u@x");

        ResponseEntity<ApiResponse<Map<String, String>>> resp = controller.warnBlacklistedUser(USER_ID, body);

        assertEquals(200, resp.getStatusCode().value());
        assertEquals("u@x", resp.getBody().getData().get("sentTo"));
        assertEquals("Warning email sent successfully.", resp.getBody().getMessage());
    }

    @Test
    void warnBlacklistedUser_blankMessage_callsService() {
        // The Bean Validation @NotBlank on WarnBlacklistRequest.message is enforced by the
        // controller layer in production; in this unit test we bypass that and trust the
        // service to reject blank messages. The service throws BadRequestException.
        WarnBlacklistRequest body = WarnBlacklistRequest.builder().message("").build();
        when(blacklistService.sendWarningEmail(USER_ID, ""))
                .thenThrow(new BadRequestException("customMessage is required"));

        assertThrows(BadRequestException.class, () -> controller.warnBlacklistedUser(USER_ID, body));
    }

    @Test
    void warnBlacklistedUser_unknownUser_throws() {
        WarnBlacklistRequest body = WarnBlacklistRequest.builder().message("hi").build();
        when(blacklistService.sendWarningEmail(USER_ID, "hi"))
                .thenThrow(new ResourceNotFoundException("User not found"));
        assertThrows(ResourceNotFoundException.class, () -> controller.warnBlacklistedUser(USER_ID, body));
    }
}
