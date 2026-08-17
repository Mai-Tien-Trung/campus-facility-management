package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.dto.request.venueBooking.VenueBookingCreateRequest;
import com.capstone.campus_facility_management.dto.request.venueBooking.VenueBookingUpdateRequest;
import com.capstone.campus_facility_management.dto.request.venueBooking.ExtensionRequestDto;
import com.capstone.campus_facility_management.dto.response.SuggestedEquipmentResponse;
import com.capstone.campus_facility_management.dto.response.venueBooking.VenueBookingResponse;
import com.capstone.campus_facility_management.dto.response.venueBooking.ExtensionRequestResponse;
import com.capstone.campus_facility_management.service.VenueBookingService;
import com.capstone.campus_facility_management.service.BookingExtensionService;
import com.capstone.campus_facility_management.service.EquipmentSuggestionService;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class VenueBookingControllerTest {

    @Mock private VenueBookingService venueBookingService;
    @Mock private BookingExtensionService bookingExtensionService;
    @Mock private EquipmentSuggestionService equipmentSuggestionService;

    private VenueBookingController controller;
    private Authentication mockAuth;
    private MockHttpServletRequest mockRequest;

    private static final String USER_EMAIL = "user@test.com";
    private static final UUID USER_ID = UUID.randomUUID();
    private static final Integer BOOKING_ID = 100;

    @BeforeEach
    void setUp() {
        controller = new VenueBookingController(
                venueBookingService,
                bookingExtensionService,
                equipmentSuggestionService
        );
        mockAuth = mock(Authentication.class);
        mockRequest = new MockHttpServletRequest();
    }

    private void setupUserAuth() {
        when(mockAuth.getName()).thenReturn(USER_EMAIL);
    }

    private void setupAdminAuth() {
        when(mockAuth.getName()).thenReturn("admin@test.com");
        when(mockAuth.getAuthorities()).thenReturn(
                (Collection) List.of(new SimpleGrantedAuthority("ADMIN"))
        );
    }

    private VenueBookingResponse sampleBookingResponse() {
        return VenueBookingResponse.builder()
                .id(BOOKING_ID)
                .venueId(1)
                .venueName("Room A1")
                .email(USER_EMAIL)
                .startTime(Instant.parse("2026-07-29T08:00:00Z"))
                .endTime(Instant.parse("2026-07-29T10:00:00Z"))
                .eventName("Test Event")
                .status(VenueBookingStatus.CONFIRMED)
                .checkInStatus(VenueCheckInStatus.NOT_CHECKED_IN)
                .createdAt(Instant.now())
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════
    // CREATE BOOKING
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("POST /create")
    class CreateBooking {

        @Test
        @DisplayName("should create booking and return 201")
        void createBooking_success() {
            setupUserAuth();
            VenueBookingCreateRequest request = VenueBookingCreateRequest.builder()
                    .venueId(1)
                    .startTime(Instant.parse("2026-07-29T08:00:00Z"))
                    .endTime(Instant.parse("2026-07-29T10:00:00Z"))
                    .eventName("Test Event")
                    .build();

            when(venueBookingService.createBooking(eq(USER_EMAIL), any()))
                    .thenReturn(sampleBookingResponse());

            ResponseEntity<ApiResponse<VenueBookingResponse>> response =
                    controller.createBooking(request, mockAuth);

            assertEquals(HttpStatus.CREATED, response.getStatusCode());
            assertEquals("Venue booking confirmed successfully.", response.getBody().getMessage());
            assertEquals(BOOKING_ID, response.getBody().getData().getId());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // CHECK-IN
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("POST /{id}/check-in")
    class CheckIn {

        @Test
        @DisplayName("should check in successfully")
        void checkIn_success() {
            setupUserAuth();
            when(venueBookingService.checkInBooking(USER_EMAIL, BOOKING_ID))
                    .thenReturn(sampleBookingResponse());

            ResponseEntity<ApiResponse<VenueBookingResponse>> response =
                    controller.checkInBooking(BOOKING_ID, mockAuth);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Venue booking checked in successfully.", response.getBody().getMessage());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // CHECK-OUT
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("POST /{id}/check-out")
    class CheckOut {

        @Test
        @DisplayName("should check out successfully")
        void checkOut_success() {
            setupUserAuth();
            when(venueBookingService.checkoutBooking(USER_EMAIL, BOOKING_ID))
                    .thenReturn(sampleBookingResponse());

            ResponseEntity<ApiResponse<VenueBookingResponse>> response =
                    controller.checkoutBooking(BOOKING_ID, mockAuth);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Venue booking checked out successfully.", response.getBody().getMessage());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET ALL BOOKING SESSIONS (ADMIN)
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("GET /sessions")
    class GetAllSessions {

        @Test
        @DisplayName("should return paginated sessions")
        void getAllSessions_success() {
            Page<VenueBookingResponse> page = new PageImpl<>(List.of(sampleBookingResponse()));
            when(venueBookingService.getAllBookingSessions(any(), anyInt(), anyInt()))
                    .thenReturn(page);

            ResponseEntity<ApiResponse<Page<VenueBookingResponse>>> response =
                    controller.getAllBookingSessions(VenueBookingStatus.CONFIRMED, 0, 10);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals(1, response.getBody().getData().getTotalElements());
            assertEquals("All venue bookings retrieved successfully.", response.getBody().getMessage());
        }

        @Test
        @DisplayName("should return sessions without status filter")
        void getAllSessions_noFilter() {
            Page<VenueBookingResponse> page = new PageImpl<>(List.of(sampleBookingResponse()));
            when(venueBookingService.getAllBookingSessions(null, 0, 10))
                    .thenReturn(page);

            ResponseEntity<ApiResponse<Page<VenueBookingResponse>>> response =
                    controller.getAllBookingSessions(null, 0, 10);

            assertEquals(HttpStatus.OK, response.getStatusCode());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET MY BOOKINGS
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("GET /my")
    class GetMyBookings {

        @Test
        @DisplayName("should return user's bookings")
        void getMyBookings_success() {
            setupUserAuth();
            Page<VenueBookingResponse> page = new PageImpl<>(List.of(sampleBookingResponse()));
            when(venueBookingService.getMyBookings(eq(USER_EMAIL), any(), anyInt(), anyInt()))
                    .thenReturn(page);

            ResponseEntity<ApiResponse<Page<VenueBookingResponse>>> response =
                    controller.getMyBookings(null, 0, 10, mockAuth);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("My venue bookings retrieved successfully.", response.getBody().getMessage());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET BOOKING BY ID
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("GET /{id}")
    class GetBookingById {

        @Test
        @DisplayName("should return booking for owner")
        void getBookingById_user() {
            setupUserAuth();
            when(mockAuth.getAuthorities()).thenReturn((Collection) List.of());
            when(venueBookingService.getBookingById(USER_EMAIL, false, BOOKING_ID))
                    .thenReturn(sampleBookingResponse());

            ResponseEntity<ApiResponse<VenueBookingResponse>> response =
                    controller.getBookingById(BOOKING_ID, mockAuth);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Venue booking retrieved successfully.", response.getBody().getMessage());
        }

        @Test
        @DisplayName("should return booking for admin")
        void getBookingById_admin() {
            setupAdminAuth();
            when(venueBookingService.getBookingById("admin@test.com", true, BOOKING_ID))
                    .thenReturn(sampleBookingResponse());

            ResponseEntity<ApiResponse<VenueBookingResponse>> response =
                    controller.getBookingById(BOOKING_ID, mockAuth);

            assertEquals(HttpStatus.OK, response.getStatusCode());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // VENUE SCHEDULE
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("GET /{venueId}/schedule")
    class GetVenueSchedule {

        @Test
        @DisplayName("should return venue schedule")
        void getVenueSchedule_success() {
            Instant from = Instant.parse("2026-07-28T00:00:00Z");
            Instant to = Instant.parse("2026-07-30T00:00:00Z");

            when(venueBookingService.getVenueScheduleByStatuses(eq(1), eq(from), eq(to), any()))
                    .thenReturn(List.of(sampleBookingResponse()));

            ResponseEntity<ApiResponse<List<VenueBookingResponse>>> response =
                    controller.getVenueSchedule(1, from, to, null);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Venue schedule retrieved successfully.", response.getBody().getMessage());
            assertEquals(1, response.getBody().getData().size());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // SESSIONS CALENDAR (GLOBAL)
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("GET /sessions/calendar")
    class GetSessionsCalendar {

        @Test
        @DisplayName("should return sessions in range")
        void getSessionsInRange_success() {
            Instant from = Instant.parse("2026-07-28T00:00:00Z");
            Instant to = Instant.parse("2026-07-30T00:00:00Z");

            when(venueBookingService.getSessionsInRange(eq(from), eq(to), any()))
                    .thenReturn(List.of(sampleBookingResponse()));

            ResponseEntity<ApiResponse<List<VenueBookingResponse>>> response =
                    controller.getSessionsInRange(from, to, null);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Sessions in range retrieved successfully.", response.getBody().getMessage());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // CANCEL BOOKING
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("PUT /{id}/cancel")
    class CancelBooking {

        @Test
        @DisplayName("should cancel booking successfully")
        void cancelBooking_success() {
            setupUserAuth();
            when(venueBookingService.cancelBooking(USER_EMAIL, BOOKING_ID))
                    .thenReturn(sampleBookingResponse());

            ResponseEntity<ApiResponse<VenueBookingResponse>> response =
                    controller.cancelBooking(BOOKING_ID, mockAuth);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Venue booking cancelled successfully.", response.getBody().getMessage());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // DELETE BOOKING
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("DELETE /delete-record/{id}")
    class DeleteBooking {

        @Test
        @DisplayName("should delete booking successfully")
        void deleteBooking_success() {
            doNothing().when(venueBookingService).deleteBooking(BOOKING_ID);

            ResponseEntity<ApiResponse<Void>> response =
                    controller.deleteBooking(BOOKING_ID);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Venue booking deleted successfully.", response.getBody().getMessage());
            verify(venueBookingService).deleteBooking(BOOKING_ID);
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET ACTIVE BOOKING BY VENUE
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("GET /{venueId}/active-booking")
    class GetActiveBookingByVenueId {

        @Test
        @DisplayName("should return active booking for venue")
        void getActiveBooking_success() {
            when(venueBookingService.getActiveBookingByVenueId(1))
                    .thenReturn(sampleBookingResponse());

            ResponseEntity<ApiResponse<VenueBookingResponse>> response =
                    controller.getActiveBookingByVenueId(1);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Venue active booking retrieved successfully.", response.getBody().getMessage());
        }

        @Test
        @DisplayName("should return null when no active booking")
        void getActiveBooking_null() {
            when(venueBookingService.getActiveBookingByVenueId(1)).thenReturn(null);

            ResponseEntity<ApiResponse<VenueBookingResponse>> response =
                    controller.getActiveBookingByVenueId(1);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertNull(response.getBody().getData());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // UPDATE BOOKING
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("PUT /{id}/update")
    class UpdateBooking {

        @Test
        @DisplayName("should update booking successfully")
        void updateBooking_success() {
            setupUserAuth();
            VenueBookingUpdateRequest request = VenueBookingUpdateRequest.builder()
                    .eventName("Updated Event")
                    .build();

            VenueBookingResponse updated = sampleBookingResponse();
            updated.setEventName("Updated Event");

            when(venueBookingService.updateBooking(USER_EMAIL, BOOKING_ID, request))
                    .thenReturn(updated);

            ResponseEntity<ApiResponse<VenueBookingResponse>> response =
                    controller.updateBooking(BOOKING_ID, request, mockAuth);

            assertEquals(HttpStatus.OK, response.getStatusCode());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // EXTENSION REQUEST ENDPOINTS
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("POST /{id}/extension")
    class SubmitExtension {

        @BeforeEach
        void setUp() {
            mockRequest = new MockHttpServletRequest();
            mockRequest.setAttribute("userId", USER_ID);
        }

        @Test
        @DisplayName("should submit extension request")
        void submitExtension_success() {
            ExtensionRequestDto request = ExtensionRequestDto.builder()
                    .newEndTime(OffsetDateTime.now().plusHours(1))
                    .reason("Need more time")
                    .build();

            ExtensionRequestResponse extResponse = ExtensionRequestResponse.builder()
                    .id(UUID.randomUUID())
                    .bookingId(BOOKING_ID)
                    .status(com.capstone.campus_facility_management.entity.BookingExtensionRequest.ExtensionStatus.PENDING)
                    .build();

            when(bookingExtensionService.submitExtensionRequest(eq(USER_ID), eq(BOOKING_ID), any()))
                    .thenReturn(extResponse);

            ResponseEntity<ApiResponse<ExtensionRequestResponse>> response =
                    controller.submitExtensionRequest(BOOKING_ID, request, mockRequest);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Extension request submitted successfully.", response.getBody().getMessage());
        }
    }

    @Nested
    @DisplayName("GET /{id}/extensions")
    class GetMyExtensions {

        @BeforeEach
        void setUp() {
            mockRequest = new MockHttpServletRequest();
            mockRequest.setAttribute("userId", USER_ID);
        }

        @Test
        @DisplayName("should return user's extension requests")
        void getMyExtensions_success() {
            ExtensionRequestResponse ext = ExtensionRequestResponse.builder()
                    .id(UUID.randomUUID())
                    .bookingId(BOOKING_ID)
                    .build();

            when(bookingExtensionService.getExtensionRequestsByUser(USER_ID))
                    .thenReturn(List.of(ext));

            ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> response =
                    controller.getMyExtensionRequests(mockRequest);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Extension requests retrieved successfully.", response.getBody().getMessage());
        }
    }

    @Nested
    @DisplayName("GET /{id}/extensions/by-booking")
    class GetExtensionsByBooking {

        @Test
        @DisplayName("should return extensions for booking")
        void getExtensionsByBooking_success() {
            setupUserAuth();
            when(mockAuth.getAuthorities()).thenReturn((Collection) List.of());

            ExtensionRequestResponse ext = ExtensionRequestResponse.builder()
                    .id(UUID.randomUUID())
                    .bookingId(BOOKING_ID)
                    .build();

            when(bookingExtensionService.getExtensionRequestsForBooking(BOOKING_ID, USER_EMAIL, false))
                    .thenReturn(List.of(ext));

            ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> response =
                    controller.getExtensionRequestsByBooking(BOOKING_ID, mockAuth);

            assertEquals(HttpStatus.OK, response.getStatusCode());
            assertEquals("Extension requests for booking retrieved successfully.", response.getBody().getMessage());
        }

        @Test
        @DisplayName("should return extensions for booking (admin)")
        void getExtensionsByBooking_admin() {
            setupAdminAuth();

            ExtensionRequestResponse ext = ExtensionRequestResponse.builder()
                    .id(UUID.randomUUID())
                    .bookingId(BOOKING_ID)
                    .build();

            when(bookingExtensionService.getExtensionRequestsForBooking(BOOKING_ID, "admin@test.com", true))
                    .thenReturn(List.of(ext));

            ResponseEntity<ApiResponse<List<ExtensionRequestResponse>>> response =
                    controller.getExtensionRequestsByBooking(BOOKING_ID, mockAuth);

            assertEquals(HttpStatus.OK, response.getStatusCode());
        }
    }

}
