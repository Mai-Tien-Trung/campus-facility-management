package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckoutType;
import com.capstone.campus_facility_management.common.enums.VenueStatus;
import com.capstone.campus_facility_management.config.VenueBookingProperties;
import com.capstone.campus_facility_management.dto.request.venueBooking.VenueBookingCreateRequest;
import com.capstone.campus_facility_management.dto.request.venueBooking.VenueBookingUpdateRequest;
import com.capstone.campus_facility_management.dto.response.venueBooking.VenueBookingResponse;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.repository.VenueRepository;
import com.capstone.campus_facility_management.service.EmailService;
import com.capstone.campus_facility_management.service.VenueInAppNotificationService;
import com.capstone.campus_facility_management.service.implement.VenueBookingServiceImpl;
import com.capstone.campus_facility_management.utils.Validators.VenueBookingValidator;
import org.springframework.security.access.AccessDeniedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VenueBookingServiceImplTest {

    @Mock private VenueBookingRepository venueBookingRepository;
    @Mock private VenueRepository venueRepository;
    @Mock private UserRepository userRepository;
    @Mock private UserBlacklistService blacklistService;
    @Mock private BookingExtensionService extensionService;
    @Mock private EmailService emailService;
    @Mock private VenueInAppNotificationService venueInAppNotificationService;

    private VenueBookingServiceImpl service;
    private final Clock clock = Clock.fixed(
            Instant.parse("2026-07-28T10:00:00Z"),
            ZoneOffset.UTC
    );

    private User testUser;
    private Venue testVenue;
    private VenueBooking testBooking;

    @BeforeEach
    void setUp() {
        VenueBookingProperties props = new VenueBookingProperties();
        service = new VenueBookingServiceImpl(
                venueBookingRepository,
                venueRepository,
                userRepository,
                blacklistService,
                extensionService,
                emailService,
                venueInAppNotificationService,
                props,
                clock
        );
        ReflectionTestUtils.setField(service, "cancelWindowHours", 24);
        ReflectionTestUtils.setField(service, "checkInAdvanceMinutes", 30);
        ReflectionTestUtils.setField(service, "checkInWindowAfterStartMinutes", 15);
        ReflectionTestUtils.setField(service, "editWindowHours", 1);
        ReflectionTestUtils.setField(service, "lateCheckInThresholdMinutes", 30);
        ReflectionTestUtils.setField(service, "frontendUrl", "http://localhost:3000");

        // Sync the static validator clock with the service's fixed clock
        VenueBookingValidator.setClock(clock);

        testUser = User.builder()
                .email("user@test.com")
                .credibilityTokens(100)
                .build();
        testUser.setId(UUID.randomUUID());

        testVenue = Venue.builder()
                .id(1)
                .name("Room A1-301")
                .status(VenueStatus.ACTIVE)
                .capacity(50)
                .location("Building A")
                .build();

        testBooking = VenueBooking.builder()
                .id(100)
                .venue(testVenue)
                .user(testUser)
                .startTime(Instant.parse("2026-07-28T14:00:00Z"))
                .endTime(Instant.parse("2026-07-28T16:00:00Z"))
                .eventName("Test Event")
                .status(VenueBookingStatus.CONFIRMED)
                .checkInStatus(VenueCheckInStatus.NOT_CHECKED_IN)
                .createdAt(Instant.parse("2026-07-28T08:00:00Z"))
                .build();
    }

    @AfterEach
    void tearDown() {
        VenueBookingValidator.clearClock();
    }

    private VenueBookingCreateRequest createRequest() {
        return VenueBookingCreateRequest.builder()
                .venueId(1)
                .startTime(Instant.parse("2026-07-29T08:00:00Z"))
                .endTime(Instant.parse("2026-07-29T10:00:00Z"))
                .eventName("New Event")
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════
    // CREATE BOOKING
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("createBooking")
    class CreateBooking {

        @Test
        @DisplayName("should create booking successfully")
        void createBooking_success() {
            VenueBookingCreateRequest request = createRequest();

            when(userRepository.findByEmail("user@test.com")).thenReturn(Optional.of(testUser));
            when(venueRepository.findById(1)).thenReturn(Optional.of(testVenue));
            when(venueBookingRepository.save(any())).thenAnswer(inv -> {
                VenueBooking b = inv.getArgument(0);
                b.setId(200);
                return b;
            });

            VenueBookingResponse response = service.createBooking("user@test.com", request);

            assertNotNull(response);
            assertEquals("Room A1-301", response.getVenueName());
            assertEquals("user@test.com", response.getEmail());
            assertEquals(VenueBookingStatus.CONFIRMED, response.getStatus());
            verify(blacklistService).checkNotBlacklisted(testUser.getId(), "tạo đặt sảnh mới");
        }

        @Test
        @DisplayName("should throw when user not found")
        void createBooking_userNotFound() {
            when(userRepository.findByEmail("unknown@test.com")).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> service.createBooking("unknown@test.com", createRequest()));
        }

        @Test
        @DisplayName("should throw when venue not found")
        void createBooking_venueNotFound() {
            when(userRepository.findByEmail("user@test.com")).thenReturn(Optional.of(testUser));
            when(venueRepository.findById(99)).thenReturn(Optional.empty());

            VenueBookingCreateRequest request = VenueBookingCreateRequest.builder()
                    .venueId(99)
                    .startTime(Instant.parse("2026-07-29T08:00:00Z"))
                    .endTime(Instant.parse("2026-07-29T10:00:00Z"))
                    .eventName("Event")
                    .build();

            assertThrows(ResourceNotFoundException.class,
                    () -> service.createBooking("user@test.com", request));
        }

        @Test
        @DisplayName("should throw when venue is not active")
        void createBooking_venueNotActive() {
            testVenue.setStatus(VenueStatus.MAINTENANCE);
            when(userRepository.findByEmail("user@test.com")).thenReturn(Optional.of(testUser));
            when(venueRepository.findById(1)).thenReturn(Optional.of(testVenue));

            assertThrows(BadRequestException.class,
                    () -> service.createBooking("user@test.com", createRequest()));
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // CHECK-IN
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("checkInBooking")
    class CheckInBooking {

        @Test
        @DisplayName("should check in successfully")
        void checkIn_success() {
            // Booking start time must be within 30 minutes from now (at 10:00 UTC)
            VenueBooking checkinBooking = VenueBooking.builder()
                    .id(101)
                    .venue(testVenue)
                    .user(testUser)
                    .startTime(Instant.parse("2026-07-28T10:30:00Z"))
                    .endTime(Instant.parse("2026-07-28T12:00:00Z"))
                    .eventName("Test Event")
                    .status(VenueBookingStatus.CONFIRMED)
                    .checkInStatus(VenueCheckInStatus.NOT_CHECKED_IN)
                    .createdAt(Instant.parse("2026-07-28T08:00:00Z"))
                    .build();

            when(venueBookingRepository.findById(101)).thenReturn(Optional.of(checkinBooking));
            when(venueBookingRepository.save(any())).thenReturn(checkinBooking);

            VenueBookingResponse response = service.checkInBooking("user@test.com", 101);

            assertNotNull(response);
            assertEquals(VenueCheckInStatus.CHECKED_IN, response.getCheckInStatus());
        }

        @Test
        @DisplayName("should throw when booking id is null")
        void checkIn_nullId() {
            assertThrows(BadRequestException.class,
                    () -> service.checkInBooking("user@test.com", null));
        }

        @Test
        @DisplayName("should throw when booking not found")
        void checkIn_notFound() {
            when(venueBookingRepository.findById(999)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> service.checkInBooking("user@test.com", 999));
        }

        @Test
        @DisplayName("should throw when user is not owner")
        void checkIn_notOwner() {
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            assertThrows(AccessDeniedException.class,
                    () -> service.checkInBooking("other@test.com", 100));
        }

        @Test
        @DisplayName("should throw when booking is not confirmed")
        void checkIn_notConfirmed() {
            testBooking.setStatus(VenueBookingStatus.COMPLETED);
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            assertThrows(BadRequestException.class,
                    () -> service.checkInBooking("user@test.com", 100));
        }

        @Test
        @DisplayName("should throw when already checked in")
        void checkIn_alreadyCheckedIn() {
            testBooking.setCheckInStatus(VenueCheckInStatus.CHECKED_IN);
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            assertThrows(BadRequestException.class,
                    () -> service.checkInBooking("user@test.com", 100));
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // CHECK-OUT
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("checkoutBooking")
    class CheckoutBooking {

        @Test
        @DisplayName("should checkout successfully")
        void checkout_success() {
            testBooking.setCheckInStatus(VenueCheckInStatus.CHECKED_IN);
            testBooking.setStartTime(clock.instant().minusSeconds(30 * 60));
            testBooking.setEndTime(clock.instant().plusSeconds(90 * 60));
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));
            when(venueBookingRepository.save(any())).thenReturn(testBooking);

            VenueBookingResponse response = service.checkoutBooking("user@test.com", 100);

            assertNotNull(response);
            assertEquals(VenueBookingStatus.COMPLETED, testBooking.getStatus());
            assertEquals(VenueCheckoutType.MANUAL, testBooking.getCheckoutType());
            assertEquals(clock.instant(), testBooking.getCheckedOutAt());
            verify(extensionService).rejectPendingExtensions(100, BookingExtensionService.CASCADE_REASON_CHECKOUT);
        }

        @Test
        @DisplayName("should record automatic completion when checkout is called after end time")
        void checkout_afterEndTimeRecordsAutoCompletion() {
            testBooking.setCheckInStatus(VenueCheckInStatus.CHECKED_IN);
            testBooking.setStartTime(clock.instant().minusSeconds(2 * 60 * 60));
            testBooking.setEndTime(clock.instant().minusSeconds(60));
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));
            when(venueBookingRepository.save(any())).thenReturn(testBooking);

            VenueBookingResponse response = service.checkoutBooking("user@test.com", 100);

            assertEquals(VenueBookingStatus.COMPLETED, testBooking.getStatus());
            assertEquals(VenueCheckoutType.AUTO, testBooking.getCheckoutType());
            assertEquals(testBooking.getEndTime(), testBooking.getCheckedOutAt());
            assertEquals("Hệ thống tự hoàn thành do đã hết giờ đặt.", testBooking.getCheckoutNote());
            assertTrue(response.getWarningMessage().contains("không bị trừ điểm uy tín"));
            verify(extensionService).rejectPendingExtensions(
                    100, BookingExtensionService.CASCADE_REASON_AUTO_COMPLETION);
        }

        @Test
        @DisplayName("should require check-in before checkout")
        void checkout_notCheckedIn() {
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            BadRequestException exception = assertThrows(BadRequestException.class,
                    () -> service.checkoutBooking("user@test.com", 100));

            assertEquals("Booking must be checked in before checkout", exception.getMessage());
            assertEquals(VenueCheckInStatus.NOT_CHECKED_IN, testBooking.getCheckInStatus());
            assertEquals(VenueBookingStatus.CONFIRMED, testBooking.getStatus());
            verify(venueBookingRepository, never()).save(any());
            verify(extensionService, never()).rejectPendingExtensions(anyInt(), anyString());
        }

        @Test
        @DisplayName("should reject checkout before booking start time")
        void checkout_beforeStartTime() {
            testBooking.setCheckInStatus(VenueCheckInStatus.CHECKED_IN);
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            BadRequestException exception = assertThrows(BadRequestException.class,
                    () -> service.checkoutBooking("user@test.com", 100));

            assertEquals("Checkout is only allowed after the booking start time", exception.getMessage());
            assertEquals(VenueBookingStatus.CONFIRMED, testBooking.getStatus());
            assertNull(testBooking.getCheckoutType());
            assertNull(testBooking.getCheckedOutAt());
            verify(venueBookingRepository, never()).save(any());
            verify(extensionService, never()).rejectPendingExtensions(anyInt(), anyString());
        }

        @Test
        @DisplayName("should throw when booking id is null")
        void checkout_nullId() {
            assertThrows(BadRequestException.class,
                    () -> service.checkoutBooking("user@test.com", null));
        }

        @Test
        @DisplayName("should throw when booking not found")
        void checkout_notFound() {
            when(venueBookingRepository.findById(999)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> service.checkoutBooking("user@test.com", 999));
        }

        @Test
        @DisplayName("should throw when user is not owner")
        void checkout_notOwner() {
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            assertThrows(AccessDeniedException.class,
                    () -> service.checkoutBooking("other@test.com", 100));
        }

        @Test
        @DisplayName("should throw when booking is not confirmed")
        void checkout_notConfirmed() {
            testBooking.setStatus(VenueBookingStatus.COMPLETED);
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            assertThrows(BadRequestException.class,
                    () -> service.checkoutBooking("user@test.com", 100));
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // CANCEL BOOKING
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("cancelBooking")
    class CancelBooking {

        @Test
        @DisplayName("should cancel booking within window")
        void cancel_success() {
            testBooking.setCreatedAt(Instant.parse("2026-07-28T09:00:00Z")); // 1 hour ago
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));
            when(venueBookingRepository.save(any())).thenReturn(testBooking);

            VenueBookingResponse response = service.cancelBooking("user@test.com", 100);

            assertNotNull(response);
            verify(extensionService).rejectPendingExtensions(100, BookingExtensionService.CASCADE_REASON_CANCEL);
        }

        @Test
        @DisplayName("should throw when booking id is null")
        void cancel_nullId() {
            assertThrows(BadRequestException.class,
                    () -> service.cancelBooking("user@test.com", null));
        }

        @Test
        @DisplayName("should throw when email is blank")
        void cancel_blankEmail() {
            assertThrows(BadRequestException.class,
                    () -> service.cancelBooking("", 100));
        }

        @Test
        @DisplayName("should throw when booking not found")
        void cancel_notFound() {
            when(venueBookingRepository.findById(999)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> service.cancelBooking("user@test.com", 999));
        }

        @Test
        @DisplayName("should throw when user is not owner")
        void cancel_notOwner() {
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            assertThrows(AccessDeniedException.class,
                    () -> service.cancelBooking("other@test.com", 100));
        }

        @Test
        @DisplayName("should throw when booking is not confirmed")
        void cancel_notConfirmed() {
            testBooking.setStatus(VenueBookingStatus.COMPLETED);
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            assertThrows(BadRequestException.class,
                    () -> service.cancelBooking("user@test.com", 100));
        }

        @Test
        @DisplayName("should throw when already checked in")
        void cancel_alreadyCheckedIn() {
            testBooking.setCheckInStatus(VenueCheckInStatus.CHECKED_IN);
            testBooking.setCreatedAt(Instant.parse("2026-07-28T09:00:00Z"));
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            assertThrows(BadRequestException.class,
                    () -> service.cancelBooking("user@test.com", 100));
            verify(venueBookingRepository, never()).save(any());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET ACTIVE BOOKINGS
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("getActiveBookings")
    class GetActiveBookings {

        @Test
        @DisplayName("should return active bookings")
        void getActiveBookings_success() {
            when(venueBookingRepository.findActiveBookings(any())).thenReturn(List.of(testBooking));

            List<VenueBookingResponse> result = service.getActiveBookings();

            assertEquals(1, result.size());
        }

        @Test
        @DisplayName("should return empty list when no active bookings")
        void getActiveBookings_empty() {
            when(venueBookingRepository.findActiveBookings(any())).thenReturn(List.of());

            List<VenueBookingResponse> result = service.getActiveBookings();

            assertTrue(result.isEmpty());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET ALL BOOKING SESSIONS
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("getAllBookingSessions")
    class GetAllBookingSessions {

        @Test
        @DisplayName("should return paginated bookings with status filter")
        void getAllBookingSessions_withStatus() {
            Page<VenueBooking> page = new PageImpl<>(List.of(testBooking));
            when(venueBookingRepository.findAdminSessionsByStartTime(any(), any())).thenReturn(page);

            Page<VenueBookingResponse> result = service.getAllBookingSessions(VenueBookingStatus.CONFIRMED, 0, 10);

            assertEquals(1, result.getTotalElements());
            verify(venueBookingRepository).findAdminSessionsByStartTime(
                    eq(VenueBookingStatus.CONFIRMED), any());
        }

        @Test
        @DisplayName("should return paginated bookings without status filter")
        void getAllBookingSessions_noStatus() {
            Page<VenueBooking> page = new PageImpl<>(List.of(testBooking));
            when(venueBookingRepository.findAdminSessionsByStartTime(isNull(), any())).thenReturn(page);

            Page<VenueBookingResponse> result = service.getAllBookingSessions(null, 0, 10);

            assertEquals(1, result.getTotalElements());
        }

        @Test
        @DisplayName("should cap size at 100")
        void getAllBookingSessions_capsSize() {
            Page<VenueBooking> page = new PageImpl<>(List.of());
            when(venueBookingRepository.findAdminSessionsByStartTime(isNull(), any())).thenReturn(page);

            service.getAllBookingSessions(null, 0, 500);

            ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
            verify(venueBookingRepository).findAdminSessionsByStartTime(isNull(), captor.capture());
            assertEquals(100, captor.getValue().getPageSize());
        }

        @Test
        @DisplayName("should reject negative page")
        void getAllBookingSessions_negativePage() {
            assertThrows(BadRequestException.class,
                    () -> service.getAllBookingSessions(null, -1, 20));
        }

        @Test
        @DisplayName("should reject non-positive size")
        void getAllBookingSessions_nonPositiveSize() {
            assertThrows(BadRequestException.class,
                    () -> service.getAllBookingSessions(null, 0, 0));
            assertThrows(BadRequestException.class,
                    () -> service.getAllBookingSessions(null, 0, -1));
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET MY BOOKINGS
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("getMyBookings")
    class GetMyBookings {

        @Test
        @DisplayName("should return user's bookings with pagination")
        void getMyBookings_success() {
            Page<VenueBooking> page = new PageImpl<>(List.of(testBooking));
            when(venueBookingRepository.findMyBookings(eq("user@test.com"), any(), any())).thenReturn(page);

            Page<VenueBookingResponse> result = service.getMyBookings("user@test.com", null, 0, 10);

            assertEquals(1, result.getTotalElements());
        }

        @Test
        @DisplayName("should throw when email is blank")
        void getMyBookings_blankEmail() {
            assertThrows(BadRequestException.class,
                    () -> service.getMyBookings("", null, 0, 10));
        }

        @Test
        @DisplayName("should throw when size is invalid")
        void getMyBookings_invalidSize() {
            assertThrows(BadRequestException.class,
                    () -> service.getMyBookings("user@test.com", null, 0, 0));
            assertThrows(BadRequestException.class,
                    () -> service.getMyBookings("user@test.com", null, 0, 101));
        }

        @Test
        @DisplayName("should throw when page is negative")
        void getMyBookings_negativePage() {
            assertThrows(BadRequestException.class,
                    () -> service.getMyBookings("user@test.com", null, -1, 10));
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET BOOKING BY ID
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("getBookingById")
    class GetBookingById {

        @Test
        @DisplayName("should return booking for owner")
        void getBookingById_owner() {
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            VenueBookingResponse response = service.getBookingById("user@test.com", false, 100);

            assertNotNull(response);
        }

        @Test
        @DisplayName("should return booking for admin")
        void getBookingById_admin() {
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            VenueBookingResponse response = service.getBookingById("admin@test.com", true, 100);

            assertNotNull(response);
        }

        @Test
        @DisplayName("should throw when id is null")
        void getBookingById_nullId() {
            assertThrows(BadRequestException.class,
                    () -> service.getBookingById("user@test.com", false, null));
        }

        @Test
        @DisplayName("should throw when booking not found")
        void getBookingById_notFound() {
            when(venueBookingRepository.findById(999)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> service.getBookingById("user@test.com", false, 999));
        }

        @Test
        @DisplayName("should throw when user is not owner and not admin")
        void getBookingById_notOwnerOrAdmin() {
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            assertThrows(AccessDeniedException.class,
                    () -> service.getBookingById("other@test.com", false, 100));
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // VENUE SCHEDULE
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("getVenueSchedule")
    class GetVenueSchedule {

        @Test
        @DisplayName("should return schedule for valid venue")
        void getVenueSchedule_success() {
            Instant from = Instant.parse("2026-07-28T00:00:00Z");
            Instant to = Instant.parse("2026-07-29T00:00:00Z");

            when(venueRepository.existsById(1)).thenReturn(true);
            when(venueBookingRepository.findVenueSchedule(1, from, to)).thenReturn(List.of(testBooking));

            List<VenueBookingResponse> result = service.getVenueSchedule(1, from, to);

            assertEquals(1, result.size());
        }

        @Test
        @DisplayName("should throw when venue id is null")
        void getVenueSchedule_nullVenueId() {
            assertThrows(BadRequestException.class,
                    () -> service.getVenueSchedule(null,
                            Instant.parse("2026-07-28T00:00:00Z"),
                            Instant.parse("2026-07-29T00:00:00Z")));
        }

        @Test
        @DisplayName("should throw when time range is null")
        void getVenueSchedule_nullTimeRange() {
            assertThrows(BadRequestException.class,
                    () -> service.getVenueSchedule(1, null, Instant.parse("2026-07-29T00:00:00Z")));
            assertThrows(BadRequestException.class,
                    () -> service.getVenueSchedule(1, Instant.parse("2026-07-28T00:00:00Z"), null));
        }

        @Test
        @DisplayName("should throw when to is before from")
        void getVenueSchedule_invertedRange() {
            assertThrows(BadRequestException.class,
                    () -> service.getVenueSchedule(1,
                            Instant.parse("2026-07-29T00:00:00Z"),
                            Instant.parse("2026-07-28T00:00:00Z")));
        }

        @Test
        @DisplayName("should throw when venue not found")
        void getVenueSchedule_venueNotFound() {
            when(venueRepository.existsById(99)).thenReturn(false);

            assertThrows(ResourceNotFoundException.class,
                    () -> service.getVenueSchedule(99,
                            Instant.parse("2026-07-28T00:00:00Z"),
                            Instant.parse("2026-07-29T00:00:00Z")));
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // DELETE BOOKING
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("deleteBooking")
    class DeleteBooking {

        @Test
        @DisplayName("should delete booking successfully")
        void deleteBooking_success() {
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            service.deleteBooking(100);

            verify(venueBookingRepository).delete(testBooking);
        }

        @Test
        @DisplayName("should throw when booking id is null")
        void deleteBooking_nullId() {
            assertThrows(BadRequestException.class,
                    () -> service.deleteBooking(null));
        }

        @Test
        @DisplayName("should throw when booking not found")
        void deleteBooking_notFound() {
            when(venueBookingRepository.findById(999)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> service.deleteBooking(999));
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET ACTIVE BOOKING BY VENUE ID
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("getActiveBookingByVenueId")
    class GetActiveBookingByVenueId {

        @Test
        @DisplayName("should return active booking for venue")
        void getActiveBookingByVenueId_success() {
            when(venueBookingRepository.findActiveBookingByVenueId(eq(1), any())).thenReturn(Optional.of(testBooking));

            VenueBookingResponse result = service.getActiveBookingByVenueId(1);

            assertNotNull(result);
            assertEquals(100, result.getId());
        }

        @Test
        @DisplayName("should return null when no active booking")
        void getActiveBookingByVenueId_null() {
            when(venueBookingRepository.findActiveBookingByVenueId(eq(1), any())).thenReturn(Optional.empty());

            VenueBookingResponse result = service.getActiveBookingByVenueId(1);

            assertNull(result);
        }

        @Test
        @DisplayName("should throw when venue id is null")
        void getActiveBookingByVenueId_nullVenueId() {
            assertThrows(BadRequestException.class,
                    () -> service.getActiveBookingByVenueId(null));
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // UPDATE BOOKING
    // ═══════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("updateBooking")
    class UpdateBooking {

        private VenueBookingUpdateRequest updateRequest;

        @BeforeEach
        void setUp() {
            // Set booking to future time to allow updates
            testBooking.setStartTime(Instant.parse("2026-07-30T14:00:00Z"));
            testBooking.setEndTime(Instant.parse("2026-07-30T16:00:00Z"));
            // createdAt = 30 min before the fixed test clock (10:00 UTC) → within edit window (1h)
            testBooking.setCreatedAt(Instant.parse("2026-07-28T09:30:00Z"));

            updateRequest = VenueBookingUpdateRequest.builder()
                    .eventName("Updated Event")
                    .build();
        }

        @Test
        @DisplayName("should update booking event name successfully")
        void updateBooking_success() {
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));
            when(venueBookingRepository.save(any())).thenReturn(testBooking);

            VenueBookingResponse response = service.updateBooking("user@test.com", 100, updateRequest);

            assertNotNull(response);
            assertEquals("Updated Event", testBooking.getEventName());
        }

        @Test
        @DisplayName("should throw when booking not found")
        void updateBooking_notFound() {
            when(venueBookingRepository.findById(999)).thenReturn(Optional.empty());

            assertThrows(ResourceNotFoundException.class,
                    () -> service.updateBooking("user@test.com", 999, updateRequest));
        }

        @Test
        @DisplayName("should throw when user is not owner")
        void updateBooking_notOwner() {
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            assertThrows(AccessDeniedException.class,
                    () -> service.updateBooking("other@test.com", 100, updateRequest));
        }

        @Test
        @DisplayName("should throw when booking is not confirmed")
        void updateBooking_notConfirmed() {
            testBooking.setStatus(VenueBookingStatus.COMPLETED);
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            assertThrows(BadRequestException.class,
                    () -> service.updateBooking("user@test.com", 100, updateRequest));
        }

        @Test
        @DisplayName("should throw when edit window has expired (more than 1h after createdAt)")
        void updateBooking_editWindowExpired() {
            // createdAt = 2h before the fixed clock (10:00 UTC) → outside the 1h edit window
            testBooking.setCreatedAt(Instant.parse("2026-07-28T08:00:00Z"));
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            BadRequestException ex = assertThrows(BadRequestException.class,
                    () -> service.updateBooking("user@test.com", 100, updateRequest));

            assertTrue(ex.getMessage().toLowerCase().contains("edit window"),
                    "Expected 'edit window' but got: " + ex.getMessage());
        }

        @Test
        @DisplayName("should throw when already checked in even if still in edit window")
        void updateBooking_alreadyCheckedIn() {
            testBooking.setCheckInStatus(VenueCheckInStatus.CHECKED_IN);
            when(venueBookingRepository.findById(100)).thenReturn(Optional.of(testBooking));

            assertThrows(BadRequestException.class,
                    () -> service.updateBooking("user@test.com", 100, updateRequest));
            verify(venueBookingRepository, never()).save(any());
        }
    }
}
