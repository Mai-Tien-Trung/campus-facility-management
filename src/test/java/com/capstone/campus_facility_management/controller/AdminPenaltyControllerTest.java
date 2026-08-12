package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.request.penalty.DeductPenaltyRequest;
import com.capstone.campus_facility_management.dto.request.penalty.PenaltyType;
import com.capstone.campus_facility_management.dto.response.penalty.PenaltyResponse;
import com.capstone.campus_facility_management.service.VenueBookingPenaltyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;
/**
 * Unit tests for {@link AdminPenaltyController}.
 *
 * <p>Covers every endpoint plus the failure branch where the service
 * refuses to restore an already-restored penalty.</p>
 */
@ExtendWith(MockitoExtension.class)
class AdminPenaltyControllerTest {

    @Mock private VenueBookingPenaltyService penaltyService;

    private AdminPenaltyController controller;

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID PENALTY_ID = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        controller = new AdminPenaltyController(penaltyService);
    }

    private PenaltyResponse samplePenalty() {
        return PenaltyResponse.builder()
                .id(PENALTY_ID)
                .userId(USER_ID)
                .userEmail("u@x")
                .tokensDeducted(10)
                .reason("NO_SHOW")
                .expiresAt(Instant.now().plusSeconds(86400 * 30))
                .isRestored(false)
                .createdAt(OffsetDateTime.now())
                .build();
    }

    @Test
    void getAllPenalties_returnsList() {
        when(penaltyService.getAllPenalties()).thenReturn(List.of(samplePenalty()));

        ResponseEntity<ApiResponse<List<PenaltyResponse>>> resp = controller.getAllPenalties();

        assertEquals(200, resp.getStatusCode().value());
        assertEquals(1, resp.getBody().getData().size());
        assertEquals("All penalties retrieved successfully.", resp.getBody().getMessage());
    }

    @Test
    void getActivePenaltiesByUser_returnsList() {
        when(penaltyService.getActivePenaltiesByUser(USER_ID)).thenReturn(List.of(samplePenalty()));

        ResponseEntity<ApiResponse<List<PenaltyResponse>>> resp = controller.getActivePenaltiesByUser(USER_ID);

        assertEquals(200, resp.getStatusCode().value());
        assertEquals(1, resp.getBody().getData().size());
        assertEquals("User active penalties retrieved successfully.", resp.getBody().getMessage());
    }

    @Test
    void getUserCredibility_returnsTokenCount() {
        when(penaltyService.getEffectiveCredibilityTokens(USER_ID)).thenReturn(73);

        ResponseEntity<ApiResponse<Integer>> resp = controller.getUserCredibility(USER_ID);

        assertEquals(200, resp.getStatusCode().value());
        assertEquals(73, resp.getBody().getData());
        assertEquals("User credibility tokens retrieved successfully.", resp.getBody().getMessage());
    }

    @Test
    void restorePenalty_returnsRestoredPenalty() {
        PenaltyResponse restored = PenaltyResponse.builder()
                .id(PENALTY_ID).userId(USER_ID).tokensDeducted(10).isRestored(true)
                .restoredAt(Instant.now()).build();
        when(penaltyService.restorePenaltyById(PENALTY_ID)).thenReturn(restored);

        ResponseEntity<ApiResponse<PenaltyResponse>> resp = controller.restorePenalty(PENALTY_ID);

        assertEquals(200, resp.getStatusCode().value());
        assertEquals(true, resp.getBody().getData().getIsRestored());
        assertEquals("Penalty restored successfully.", resp.getBody().getMessage());
    }

    @Test
    void restorePenalty_alreadyRestored_propIllegalState() {
        when(penaltyService.restorePenaltyById(PENALTY_ID))
                .thenThrow(new IllegalStateException("Penalty already restored: " + PENALTY_ID));

        assertThrows(IllegalStateException.class, () -> controller.restorePenalty(PENALTY_ID));
    }

    @Test
    void deductPenalty_venue_returnsCreatedPenalty() {
        Instant expiresAt = Instant.now().plus(30, ChronoUnit.DAYS);
        DeductPenaltyRequest req = new DeductPenaltyRequest();
        req.setTokens(15);
        req.setReason("Đánh giá thấp hành vi");
        req.setType(PenaltyType.VENUE);
        req.setExpiresAt(expiresAt);

        PenaltyResponse created = PenaltyResponse.builder()
                .id(PENALTY_ID).userId(USER_ID).userEmail("u@x")
                .tokensDeducted(15)
                .reason("ADMIN_DEDUCT: Đánh giá thấp hành vi")
                .expiresAt(expiresAt)
                .isRestored(false)
                .createdAt(OffsetDateTime.now())
                .build();

        when(penaltyService.adminDeductPenalty(USER_ID, 15, req.getReason(), PenaltyType.VENUE, expiresAt))
                .thenReturn(created);

        ResponseEntity<ApiResponse<PenaltyResponse>> resp = controller.deductPenalty(USER_ID, req);

        assertEquals(200, resp.getStatusCode().value());
        assertEquals(15, resp.getBody().getData().getTokensDeducted());
        assertEquals(PenaltyType.VENUE, req.getType());
        assertEquals("Penalty applied successfully.", resp.getBody().getMessage());
    }

    @Test
    void deductPenalty_borrow_delegatesToService() {
        Instant expiresAt = Instant.now().plus(7, ChronoUnit.DAYS);
        DeductPenaltyRequest req = new DeductPenaltyRequest();
        req.setTokens(10);
        req.setReason("Lạm dụng thiết bị");
        req.setType(PenaltyType.BORROW);
        req.setExpiresAt(expiresAt);

        PenaltyResponse created = PenaltyResponse.builder()
                .id(PENALTY_ID).userId(USER_ID).tokensDeducted(10)
                .reason("ADMIN_DEDUCT: Lạm dụng thiết bị")
                .expiresAt(expiresAt)
                .isRestored(false)
                .createdAt(OffsetDateTime.now())
                .build();

        when(penaltyService.adminDeductPenalty(USER_ID, 10, req.getReason(), PenaltyType.BORROW, expiresAt))
                .thenReturn(created);

        ResponseEntity<ApiResponse<PenaltyResponse>> resp = controller.deductPenalty(USER_ID, req);

        assertEquals(200, resp.getStatusCode().value());
        assertEquals(PenaltyType.BORROW, req.getType());
        assertEquals(10, resp.getBody().getData().getTokensDeducted());
    }

    @Test
    void deductPenalty_invalidTokens_throwsIllegalArgument() {
        DeductPenaltyRequest req = new DeductPenaltyRequest();
        req.setTokens(0);
        req.setReason("invalid");
        req.setType(PenaltyType.VENUE);
        req.setExpiresAt(Instant.now().plus(1, ChronoUnit.DAYS));

        when(penaltyService.adminDeductPenalty(USER_ID, 0, "invalid", PenaltyType.VENUE, req.getExpiresAt()))
                .thenThrow(new IllegalArgumentException("Tokens to deduct must be positive"));

        assertThrows(IllegalArgumentException.class, () -> controller.deductPenalty(USER_ID, req));
    }
}
