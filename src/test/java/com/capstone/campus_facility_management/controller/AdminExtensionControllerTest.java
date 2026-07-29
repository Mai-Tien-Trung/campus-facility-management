package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.config.JwtAuthFilter;
import com.capstone.campus_facility_management.dto.request.venueBooking.ExtensionDecisionDto;
import com.capstone.campus_facility_management.dto.response.venueBooking.ExtensionRequestResponse;
import com.capstone.campus_facility_management.entity.BookingExtensionRequest;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.service.BookingExtensionService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Unit tests for {@link AdminExtensionController}.
 *
 * <p>Covers every endpoint plus the failure branches.
 * Spring Security annotations (@PreAuthorize) are not exercised here —
 * they are validated at integration-test time.</p>
 */
@ExtendWith(MockitoExtension.class)
class AdminExtensionControllerTest {

    @Mock private BookingExtensionService extensionService;
    @Mock private HttpServletRequest httpRequest;

    private AdminExtensionController controller;

    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final UUID EXTENSION_ID = UUID.randomUUID();
    private static final UUID OTHER_ADMIN_ID = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        controller = new AdminExtensionController(extensionService);
    }

    private ExtensionRequestResponse sampleResponse(BookingExtensionRequest.ExtensionStatus status) {
        return ExtensionRequestResponse.builder()
                .id(EXTENSION_ID)
                .bookingId(1)
                .eventName("Workshop AI")
                .userId(UUID.randomUUID())
                .userEmail("user@fpt.edu.vn")
                .originalEndTime(Instant.parse("2026-07-20T10:00:00Z").atOffset(ZoneOffset.UTC))
                .newEndTime(Instant.parse("2026-07-20T12:00:00Z").atOffset(ZoneOffset.UTC))
                .reason("Need more time")
                .status(status)
                .decidedAt(Instant.now())
                .decidedBy(ADMIN_ID)
                .adminNote("Approved by admin")
                .createdAt(OffsetDateTime.now())
                .build();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // GET /pending
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class GetPendingExtensions {

        @Test
        void returnsEmptyList() {
            when(extensionService.getPendingExtensionRequests()).thenReturn(List.of());

            ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> resp = controller.getPendingExtensions();

            assertEquals(200, resp.getStatusCode().value());
            assertTrue(resp.getBody().getData().isEmpty());
            assertTrue(resp.getBody().getMessage().contains("Pending"));
            verify(extensionService).getPendingExtensionRequests();
        }

        @Test
        void returnsPendingRequests() {
            ExtensionRequestResponse pending = sampleResponse(BookingExtensionRequest.ExtensionStatus.PENDING);
            when(extensionService.getPendingExtensionRequests()).thenReturn(List.of(pending));

            ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> resp = controller.getPendingExtensions();

            assertEquals(200, resp.getStatusCode().value());
            assertEquals(1, resp.getBody().getData().size());
            assertEquals(BookingExtensionRequest.ExtensionStatus.PENDING, resp.getBody().getData().get(0).getStatus());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // GET /history
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class GetExtensionHistory {

        @Test
        void returnsHistoryWithNoFilter() {
            when(extensionService.getExtensionHistory(null)).thenReturn(List.of());

            ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> resp =
                    controller.getExtensionHistory(null);

            assertEquals(200, resp.getStatusCode().value());
            verify(extensionService).getExtensionHistory(null);
        }

        @Test
        void returnsHistoryFilteredByStatus() {
            ExtensionRequestResponse approved = sampleResponse(BookingExtensionRequest.ExtensionStatus.APPROVED);
            when(extensionService.getExtensionHistory(BookingExtensionRequest.ExtensionStatus.APPROVED))
                    .thenReturn(List.of(approved));

            ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> resp =
                    controller.getExtensionHistory(BookingExtensionRequest.ExtensionStatus.APPROVED);

            assertEquals(200, resp.getStatusCode().value());
            assertEquals(1, resp.getBody().getData().size());
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // GET /decisions/by-admin/{adminId}
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class GetDecisionsByAdmin {

        @Test
        void returnsDecisionsForSpecificAdmin() {
            ExtensionRequestResponse approved = sampleResponse(BookingExtensionRequest.ExtensionStatus.APPROVED);
            when(extensionService.getDecisionsByAdmin(OTHER_ADMIN_ID, null))
                    .thenReturn(List.of(approved));

            ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> resp =
                    controller.getDecisionsByAdmin(OTHER_ADMIN_ID, null);

            assertEquals(200, resp.getStatusCode().value());
            assertEquals(1, resp.getBody().getData().size());
        }

        @Test
        void returnsDecisionsFilteredByStatus() {
            when(extensionService.getDecisionsByAdmin(OTHER_ADMIN_ID, BookingExtensionRequest.ExtensionStatus.REJECTED))
                    .thenReturn(List.of());

            ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> resp =
                    controller.getDecisionsByAdmin(OTHER_ADMIN_ID, BookingExtensionRequest.ExtensionStatus.REJECTED);

            assertEquals(200, resp.getStatusCode().value());
            verify(extensionService).getDecisionsByAdmin(OTHER_ADMIN_ID, BookingExtensionRequest.ExtensionStatus.REJECTED);
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // GET /decisions/me
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class GetMyDecisions {

        @Test
        void returnsDecisionsForAuthenticatedAdmin() {
            when(httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(ADMIN_ID);
            when(extensionService.getDecisionsByAdmin(ADMIN_ID, null)).thenReturn(List.of());

            ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> resp =
                    controller.getMyDecisions(null, httpRequest);

            assertEquals(200, resp.getStatusCode().value());
            assertTrue(resp.getBody().getMessage().contains("My decisions"));
            verify(extensionService).getDecisionsByAdmin(ADMIN_ID, null);
        }

        @Test
        void returnsDecisionsFilteredByStatus() {
            when(httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(ADMIN_ID);
            when(extensionService.getDecisionsByAdmin(ADMIN_ID, BookingExtensionRequest.ExtensionStatus.APPROVED))
                    .thenReturn(List.of());

            ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> resp =
                    controller.getMyDecisions(BookingExtensionRequest.ExtensionStatus.APPROVED, httpRequest);

            assertEquals(200, resp.getStatusCode().value());
            verify(extensionService).getDecisionsByAdmin(ADMIN_ID, BookingExtensionRequest.ExtensionStatus.APPROVED);
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // POST /{extensionId}/approve
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class ApproveExtension {

        @Test
        void approvesExtensionSuccessfully() {
            when(httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(ADMIN_ID);
            ExtensionRequestResponse approved = sampleResponse(BookingExtensionRequest.ExtensionStatus.APPROVED);
            ExtensionDecisionDto dto = new ExtensionDecisionDto();
            dto.setNote("Approved — room available");
            when(extensionService.processExtensionRequest(eq(EXTENSION_ID), eq(ADMIN_ID), eq(true), any()))
                    .thenReturn(approved);

            ResponseEntity<ApiResponse<ExtensionRequestResponse>> resp =
                    controller.approveExtension(EXTENSION_ID, dto, httpRequest);

            assertEquals(200, resp.getStatusCode().value());
            assertEquals(BookingExtensionRequest.ExtensionStatus.APPROVED, resp.getBody().getData().getStatus());
            assertTrue(resp.getBody().getMessage().contains("approved"));
        }

        @Test
        void propagateServiceExceptionWhenExtensionNotFound() {
            when(httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(ADMIN_ID);
            ExtensionDecisionDto dto = new ExtensionDecisionDto();
            dto.setNote("Test");
            when(extensionService.processExtensionRequest(eq(EXTENSION_ID), eq(ADMIN_ID), eq(true), any()))
                    .thenThrow(new ResourceNotFoundException("Extension not found"));

            assertThrows(ResourceNotFoundException.class,
                    () -> controller.approveExtension(EXTENSION_ID, dto, httpRequest));
        }

        @Test
        void propagateServiceExceptionWhenAlreadyProcessed() {
            when(httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(ADMIN_ID);
            ExtensionDecisionDto dto = new ExtensionDecisionDto();
            dto.setNote("Test");
            when(extensionService.processExtensionRequest(eq(EXTENSION_ID), eq(ADMIN_ID), eq(true), any()))
                    .thenThrow(new BadRequestException("Already processed"));

            assertThrows(BadRequestException.class,
                    () -> controller.approveExtension(EXTENSION_ID, dto, httpRequest));
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // POST /{extensionId}/reject
    // ─────────────────────────────────────────────────────────────────────────

    @Nested
    class RejectExtension {

        @Test
        void rejectsExtensionSuccessfully() {
            when(httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(ADMIN_ID);
            ExtensionRequestResponse rejected = sampleResponse(BookingExtensionRequest.ExtensionStatus.REJECTED);
            ExtensionDecisionDto dto = new ExtensionDecisionDto();
            dto.setNote("Conflict with next booking");
            when(extensionService.processExtensionRequest(eq(EXTENSION_ID), eq(ADMIN_ID), eq(false), any()))
                    .thenReturn(rejected);

            ResponseEntity<ApiResponse<ExtensionRequestResponse>> resp =
                    controller.rejectExtension(EXTENSION_ID, dto, httpRequest);

            assertEquals(200, resp.getStatusCode().value());
            assertEquals(BookingExtensionRequest.ExtensionStatus.REJECTED, resp.getBody().getData().getStatus());
            assertTrue(resp.getBody().getMessage().contains("rejected"));
        }

        @Test
        void propagateServiceExceptionWhenExtensionNotFound() {
            when(httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(ADMIN_ID);
            ExtensionDecisionDto dto = new ExtensionDecisionDto();
            dto.setNote("Test");
            when(extensionService.processExtensionRequest(eq(EXTENSION_ID), eq(ADMIN_ID), eq(false), any()))
                    .thenThrow(new ResourceNotFoundException("Extension not found"));

            assertThrows(ResourceNotFoundException.class,
                    () -> controller.rejectExtension(EXTENSION_ID, dto, httpRequest));
        }

        @Test
        void propagateServiceExceptionWhenAlreadyProcessed() {
            when(httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE)).thenReturn(ADMIN_ID);
            ExtensionDecisionDto dto = new ExtensionDecisionDto();
            dto.setNote("Test");
            when(extensionService.processExtensionRequest(eq(EXTENSION_ID), eq(ADMIN_ID), eq(false), any()))
                    .thenThrow(new BadRequestException("Already processed"));

            assertThrows(BadRequestException.class,
                    () -> controller.rejectExtension(EXTENSION_ID, dto, httpRequest));
        }
    }
}
