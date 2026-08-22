package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckoutType;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.service.BookingExtensionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VenueBookingAutoCompletionSchedulerTest {

    @Mock private VenueBookingRepository venueBookingRepository;
    @Mock private BookingExtensionService extensionService;

    private VenueBookingAutoCompletionScheduler scheduler;
    private final Clock clock = Clock.fixed(Instant.parse("2026-08-22T10:00:00Z"), ZoneOffset.UTC);

    @BeforeEach
    void setUp() {
        scheduler = new VenueBookingAutoCompletionScheduler(venueBookingRepository, extensionService, clock);
    }

    @Test
    @DisplayName("tự hoàn thành booking đã check-in khi hết giờ và không phạt")
    void completeExpiredCheckedInBooking() {
        VenueBooking booking = VenueBooking.builder()
                .id(100)
                .status(VenueBookingStatus.CONFIRMED)
                .checkInStatus(VenueCheckInStatus.CHECKED_IN)
                .endTime(Instant.parse("2026-08-22T09:55:00Z"))
                .penaltyApplied(false)
                .penaltyTokens(0)
                .build();
        when(venueBookingRepository.findBookingsReadyForAutoCompletion(clock.instant()))
                .thenReturn(List.of(booking));

        scheduler.completeExpiredCheckedInBookings();

        assertEquals(VenueBookingStatus.COMPLETED, booking.getStatus());
        assertEquals(VenueCheckoutType.AUTO, booking.getCheckoutType());
        assertEquals(booking.getEndTime(), booking.getCheckedOutAt());
        assertEquals(VenueBookingAutoCompletionScheduler.AUTO_CHECKOUT_NOTE, booking.getCheckoutNote());
        assertFalse(Boolean.TRUE.equals(booking.getPenaltyApplied()));
        assertEquals(0, booking.getPenaltyTokens());
        verify(venueBookingRepository).save(booking);
        verify(extensionService).rejectPendingExtensions(
                100, BookingExtensionService.CASCADE_REASON_AUTO_COMPLETION);
    }

    @Test
    @DisplayName("bỏ qua booking không còn đủ điều kiện khi xử lý")
    void skipBookingThatChangedBeforeProcessing() {
        VenueBooking booking = VenueBooking.builder()
                .id(100)
                .status(VenueBookingStatus.COMPLETED)
                .checkInStatus(VenueCheckInStatus.CHECKED_IN)
                .endTime(Instant.parse("2026-08-22T09:55:00Z"))
                .build();
        when(venueBookingRepository.findBookingsReadyForAutoCompletion(clock.instant()))
                .thenReturn(List.of(booking));

        scheduler.completeExpiredCheckedInBookings();

        verify(venueBookingRepository, never()).save(any());
        verifyNoInteractions(extensionService);
    }
}
