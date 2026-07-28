package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.config.JwtAuthFilter;
import com.capstone.campus_facility_management.dto.response.penalty.PenaltyResponse;
import com.capstone.campus_facility_management.service.EquipmentBorrowPenaltyService;
import com.capstone.campus_facility_management.service.VenueBookingPenaltyService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link CredibilityController}.
 *
 * <p>Covers all three endpoints, the admin-bypass branch in the
 * owner-check, and the access-denied branch when the user is not the
 * owner and not an admin.</p>
 */
@ExtendWith(MockitoExtension.class)
class CredibilityControllerTest {

    @Mock private VenueBookingPenaltyService penaltyService;
    @Mock private EquipmentBorrowPenaltyService equipmentBorrowPenaltyService;
    @Mock private HttpServletRequest request;

    private CredibilityController controller;

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID OTHER_USER_ID = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        controller = new CredibilityController(penaltyService, equipmentBorrowPenaltyService);
        SecurityContextHolder.clearContext();
    }

    private Authentication adminAuth() {
        return new UsernamePasswordAuthenticationToken(
                "admin", "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    private Authentication userAuth() {
        return new UsernamePasswordAuthenticationToken(
                "user", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    private PenaltyResponse samplePenalty() {
        return PenaltyResponse.builder()
                .id(UUID.randomUUID())
                .userId(USER_ID)
                .tokensDeducted(10)
                .reason("NO_SHOW")
                .expiresAt(Instant.now().plusSeconds(86400))
                .isRestored(false)
                .createdAt(OffsetDateTime.now())
                .build();
    }

    // ─── GET /api/v1/users/{userId}/credibility ───────────────────────────────

    @Test
    void getCredibility_owner_returnsTokens() {
        when(request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(USER_ID);
        when(penaltyService.getEffectiveCredibilityTokens(USER_ID)).thenReturn(73);

        ResponseEntity<ApiResponse<Integer>> resp = controller.getCredibility(USER_ID, userAuth(), request);

        assertEquals(200, resp.getStatusCode().value());
        assertEquals(73, resp.getBody().getData());
        assertEquals("Credibility tokens retrieved successfully.", resp.getBody().getMessage());
    }

    @Test
    void getCredibility_admin_returnsTokens() {
        when(penaltyService.getEffectiveCredibilityTokens(USER_ID)).thenReturn(99);

        ResponseEntity<ApiResponse<Integer>> resp = controller.getCredibility(USER_ID, adminAuth(), request);

        assertEquals(200, resp.getStatusCode().value());
        assertEquals(99, resp.getBody().getData());
    }

    @Test
    void getCredibility_otherUser_throwsAccessDenied() {
        when(request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(OTHER_USER_ID);

        assertThrows(AccessDeniedException.class,
                () -> controller.getCredibility(USER_ID, userAuth(), request));
    }

    @Test
    void getCredibility_nullJwtAttribute_throwsAccessDenied() {
        when(request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(null);

        assertThrows(AccessDeniedException.class,
                () -> controller.getCredibility(USER_ID, userAuth(), request));
    }

    // ─── GET /api/v1/users/{userId}/penalties ──────────────────────────────────

    @Test
    void getActivePenalties_owner_returnsList() {
        when(request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(USER_ID);
        when(penaltyService.getActivePenaltiesByUser(USER_ID)).thenReturn(List.of(samplePenalty()));

        ResponseEntity<ApiResponse<List<PenaltyResponse>>> resp =
                controller.getActivePenalties(USER_ID, userAuth(), request);

        assertEquals(1, resp.getBody().getData().size());
        assertEquals("Active penalties retrieved successfully.", resp.getBody().getMessage());
    }

    @Test
    void getActivePenalties_admin_returnsList() {
        when(penaltyService.getActivePenaltiesByUser(USER_ID)).thenReturn(List.of(samplePenalty()));

        ResponseEntity<ApiResponse<List<PenaltyResponse>>> resp =
                controller.getActivePenalties(USER_ID, adminAuth(), request);

        assertEquals(1, resp.getBody().getData().size());
    }

    @Test
    void getActivePenalties_otherUser_throwsAccessDenied() {
        when(request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(OTHER_USER_ID);

        assertThrows(AccessDeniedException.class,
                () -> controller.getActivePenalties(USER_ID, userAuth(), request));
    }

    // ─── GET /api/v1/users/{userId}/penalties/equipment-borrow ────────────────

    @Test
    void getEquipmentBorrowActivePenaltyTokens_owner_returnsCount() {
        when(request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(USER_ID);
        when(equipmentBorrowPenaltyService.getActivePenaltyTokens(USER_ID)).thenReturn(25);

        ResponseEntity<ApiResponse<Integer>> resp =
                controller.getEquipmentBorrowActivePenaltyTokens(USER_ID, userAuth(), request);

        assertEquals(200, resp.getStatusCode().value());
        assertEquals(25, resp.getBody().getData());
        assertEquals("Equipment borrow active penalty tokens retrieved.", resp.getBody().getMessage());
    }

    @Test
    void getEquipmentBorrowActivePenaltyTokens_admin_returnsCount() {
        when(equipmentBorrowPenaltyService.getActivePenaltyTokens(USER_ID)).thenReturn(30);

        ResponseEntity<ApiResponse<Integer>> resp =
                controller.getEquipmentBorrowActivePenaltyTokens(USER_ID, adminAuth(), request);

        assertEquals(30, resp.getBody().getData());
    }

    @Test
    void getEquipmentBorrowActivePenaltyTokens_otherUser_throwsAccessDenied() {
        when(request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(OTHER_USER_ID);

        assertThrows(AccessDeniedException.class,
                () -> controller.getEquipmentBorrowActivePenaltyTokens(USER_ID, userAuth(), request));
    }

    @Test
    void getCredibility_adminWithAdminAuthorityString_returnsTokens() {
        // Edge case: the isAdmin() check accepts both "ADMIN" and "ROLE_ADMIN".
        Authentication auth = new UsernamePasswordAuthenticationToken(
                "admin", "n/a", List.of(new SimpleGrantedAuthority("ADMIN")));
        when(penaltyService.getEffectiveCredibilityTokens(USER_ID)).thenReturn(10);

        ResponseEntity<ApiResponse<Integer>> resp = controller.getCredibility(USER_ID, auth, request);

        assertEquals(10, resp.getBody().getData());
    }

    @Test
    void getCredibility_nullAuthentication_treatedAsNotAdmin() {
        // The early-return branch in isAdmin() when the authentication is null.
        when(request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(OTHER_USER_ID);

        assertThrows(AccessDeniedException.class,
                () -> controller.getCredibility(USER_ID, null, request));
    }

    @Test
    void getActivePenalties_nullAuthentication_isNotAdmin() {
        when(request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(OTHER_USER_ID);

        assertThrows(AccessDeniedException.class,
                () -> controller.getActivePenalties(USER_ID, null, request));
    }

    @Test
    void getEquipmentBorrow_nullAuthentication_isNotAdmin() {
        when(request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(OTHER_USER_ID);

        assertThrows(AccessDeniedException.class,
                () -> controller.getEquipmentBorrowActivePenaltyTokens(USER_ID, null, request));
    }
}
