package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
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
}
