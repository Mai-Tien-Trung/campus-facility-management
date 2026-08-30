package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.config.VenueBookingProperties;
import com.capstone.campus_facility_management.dto.request.venueBooking.ExtensionDecisionDto;
import com.capstone.campus_facility_management.dto.request.venueBooking.ExtensionRequestDto;
import com.capstone.campus_facility_management.dto.response.venueBooking.ExtensionRequestResponse;
import com.capstone.campus_facility_management.entity.BookingExtensionRequest;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.BookingExtensionRequestRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.service.BookingExtensionService;
import com.capstone.campus_facility_management.service.UserBlacklistService;
import com.capstone.campus_facility_management.service.VenueInAppNotificationService;
import com.capstone.campus_facility_management.utils.Validators.VenueBookingValidator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Service
@Slf4j
public class BookingExtensionServiceImpl implements BookingExtensionService {

    private final BookingExtensionRequestRepository extensionRepository;
    private final VenueBookingRepository bookingRepository;
    private final VenueBookingProperties venueBookingProperties;
    private final Clock clock;
    private final UserBlacklistService blacklistService;
    private final VenueInAppNotificationService venueInAppNotificationService;

    /**
     * Lombok-generated constructor for Spring DI; kept explicit so the
     * extra {@code Clock} parameter is obvious to test setup.
     */
    public BookingExtensionServiceImpl(
            BookingExtensionRequestRepository extensionRepository,
            VenueBookingRepository bookingRepository,
            VenueBookingProperties venueBookingProperties,
            Clock clock,
            UserBlacklistService blacklistService,
            VenueInAppNotificationService venueInAppNotificationService) {
        this.extensionRepository = extensionRepository;
        this.bookingRepository = bookingRepository;
        this.venueBookingProperties = venueBookingProperties;
        this.clock = clock;
        this.blacklistService = blacklistService;
        this.venueInAppNotificationService = venueInAppNotificationService;
    }

    @Override
    @Transactional
    public ExtensionRequestResponse submitExtensionRequest(UUID userId, Integer bookingId, ExtensionRequestDto request) {
        VenueBooking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));

        // S1: Owner only
        if (booking.getUser() == null || !booking.getUser().getId().equals(userId)) {
            throw new BadRequestException("You can only request extension for your own booking");
        }

        blacklistService.checkNotBlacklisted(userId, "gửi yêu cầu gia hạn đặt sảnh");

        // S2: Booking must be CONFIRMED
        if (booking.getStatus() != VenueBookingStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed bookings can be extended");
        }

        Instant now = clock.instant();
        Instant bookingEndTime = booking.getEndTime();
        Instant startTimeInstant = booking.getStartTime();

        // S3: Single in-flight – no other PENDING extension for this booking
        if (extensionRepository.existsByBookingIdAndStatus(
                bookingId, BookingExtensionRequest.ExtensionStatus.PENDING)) {
            throw new BadRequestException("This booking already has a pending extension request");
        }

        // S4: Submission deadline – must submit before endTime − lead minutes
        int approvalLeadMinutes = venueBookingProperties.getExtensionApprovalLeadMinutes();
        Instant submissionDeadline = bookingEndTime.minus(approvalLeadMinutes, java.time.temporal.ChronoUnit.MINUTES);
        if (now.isAfter(submissionDeadline)) {
            throw new BadRequestException(
                    "Extension must be submitted at least " + approvalLeadMinutes
                            + " minutes before the booking end time");
        }

        // S6: Check-in is mandatory before requesting an extension.
        // Users must physically check in to their current session before they can ask
        // for more time — regardless of whether the booking has started or not.
        // (Pre-start grace no longer applies: prevents abuse of pre-emptive extensions.)
        if (booking.getCheckInStatus() != VenueCheckInStatus.CHECKED_IN) {
            throw new BadRequestException(
                    "You must check in to the current booking before requesting an extension"
            );
        }

        // Validate newEndTime
        OffsetDateTime newEndTime = request.getNewEndTime();
        if (newEndTime == null) {
            throw new BadRequestException("New end time is required");
        }
        Instant newEndTimeInstant = newEndTime.toInstant();

        // S7: newEndTime must be after current endTime
        if (!newEndTimeInstant.isAfter(bookingEndTime)) {
            throw new BadRequestException("New end time must be after the current end time");
        }

        // S8: newEndTime must be in the future (no past extensions)
        if (!newEndTimeInstant.isAfter(now)) {
            throw new BadRequestException("New end time must be in the future");
        }

        // S9: newEndTime cannot exceed endTime + maxExtensionHours (using existing config)
        int maxExtHours = venueBookingProperties.getMaxExtensionHours();
        Instant maxAllowedEndTime = bookingEndTime.plus(maxExtHours, java.time.temporal.ChronoUnit.HOURS);
        if (newEndTimeInstant.isAfter(maxAllowedEndTime)) {
            throw new BadRequestException(
                    "Extension cannot exceed " + maxExtHours
                            + " hours beyond the current end time");
        }

        // S10: Khoảng gia hạn vẫn phải đúng thứ tự thời gian và mốc phút hợp lệ.
        VenueBookingValidator.validateExtensionTimeRange(startTimeInstant, newEndTimeInstant);

        // S11: Max number of APPROVED extensions per booking
        int maxExtensions = venueBookingProperties.getMaxExtensionsPerBooking();
        if (maxExtensions > 0) {
            long approvedCount = extensionRepository
                    .findByBookingIdAndStatus(bookingId, BookingExtensionRequest.ExtensionStatus.APPROVED).size();
            if (approvedCount >= maxExtensions) {
                throw new BadRequestException(
                        "Maximum " + maxExtensions + " extensions per booking reached");
            }
        }

        BookingExtensionRequest extension = BookingExtensionRequest.builder()
                .booking(booking)
                .user(booking.getUser())
                .originalEndTime(bookingEndTime)
                .newEndTime(newEndTime)
                .reason(request.getReason())
                .status(BookingExtensionRequest.ExtensionStatus.PENDING)
                .build();

        BookingExtensionRequest saved = extensionRepository.save(extension);
        log.info("Extension request submitted for booking {} by user {}", bookingId, userId);
        // Touch LAZY venue/user trước REQUIRES_NEW — session hiện tại còn mở.
        if (booking.getVenue() != null) {
            booking.getVenue().getName();
        }
        if (booking.getUser() != null) {
            booking.getUser().getFullName();
        }
        notifyAdminsNewExtensionQuietly(saved);

        return toResponse(saved);
    }

    @Override
    @Transactional
    public ExtensionRequestResponse processExtensionRequest(UUID extensionId, UUID adminId,
            boolean approve, ExtensionDecisionDto decision) {
        BookingExtensionRequest extension = extensionRepository.findById(extensionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Extension request not found with id: " + extensionId));

        // A1: Extension must be PENDING
        if (extension.getStatus() != BookingExtensionRequest.ExtensionStatus.PENDING) {
            throw new BadRequestException("This extension request has already been processed");
        }

        if (decision == null || decision.getNote() == null || decision.getNote().isBlank()) {
            throw new BadRequestException("Admin note is required");
        }

        Instant now = clock.instant();
        Instant startTimeInstant = extension.getBooking().getStartTime();

        if (approve) {
            VenueBooking booking = extension.getBooking();
            blacklistService.checkNotBlacklisted(
                    booking.getUser().getId(), "duyệt gia hạn đặt sảnh");
            OffsetDateTime newEndTime = extension.getNewEndTime();
            Instant newEndTimeInstant = newEndTime.toInstant();

            // A2: Re-check booking is still CONFIRMED (race: NO_SHOW may have been set by scheduler)
            if (booking.getStatus() != VenueBookingStatus.CONFIRMED) {
                throw new BadRequestException(
                        "Booking is no longer active (current status: " + booking.getStatus()
                                + "). Cannot approve extension.");
            }

            // A3: Re-check newEndTime is still in the future
            if (!newEndTimeInstant.isAfter(now)) {
                throw new BadRequestException(
                        "Cannot approve: new end time is already in the past");
            }

            // A4/A5: No overlap + buffer with new endTime
            VenueBookingValidator.validateNoOverlap(startTimeInstant, newEndTimeInstant,
                    booking.getVenue().getId(), bookingRepository, booking.getId());
            VenueBookingValidator.validateBufferBetweenBookings(startTimeInstant, newEndTimeInstant,
                    booking.getVenue().getId(), bookingRepository, booking.getId());

            booking.setEndTime(newEndTimeInstant);
            bookingRepository.save(booking);

            extension.setStatus(BookingExtensionRequest.ExtensionStatus.APPROVED);
            log.info("Extension request {} approved for booking {} by admin {}",
                    extensionId, booking.getId(), adminId);
        } else {
            extension.setStatus(BookingExtensionRequest.ExtensionStatus.REJECTED);
            log.info("Extension request {} rejected for booking {} by admin {}",
                    extensionId, extension.getBooking().getId(), adminId);
        }

        extension.setDecidedAt(now);
        extension.setDecidedBy(adminId);
        extension.setAdminNote(decision.getNote());

        BookingExtensionRequest saved = extensionRepository.save(extension);
        touchExtensionForNotify(saved);
        notifyRequesterExtensionDecisionQuietly(saved, approve);
        return toResponse(saved);
    }

    @Override
    @Transactional
    public void rejectPendingExtensions(Integer bookingId, String reason) {
        List<BookingExtensionRequest> pending = extensionRepository
                .findByBookingIdAndStatus(bookingId, BookingExtensionRequest.ExtensionStatus.PENDING);
        Instant now = clock.instant();
        for (BookingExtensionRequest ext : pending) {
            ext.setStatus(BookingExtensionRequest.ExtensionStatus.REJECTED);
            ext.setDecidedAt(now);
            ext.setAdminNote(reason);
            BookingExtensionRequest saved = extensionRepository.save(ext);
            log.info("Auto-rejected extension {} for booking {} — reason: {}",
                    ext.getId(), bookingId, reason);
            touchExtensionForNotify(saved);
            notifyRequesterExtensionDecisionQuietly(saved, false);
        }
    }

    // ─── Read-only queries ────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<ExtensionRequestResponse> getPendingExtensionRequests() {
        return extensionRepository.findAllFiltered(BookingExtensionRequest.ExtensionStatus.PENDING).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExtensionRequestResponse> getExtensionHistory(
            BookingExtensionRequest.ExtensionStatus status
    ) {
        return extensionRepository.findAllFiltered(status).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExtensionRequestResponse> getDecisionsByAdmin(
            UUID adminId,
            BookingExtensionRequest.ExtensionStatus status
    ) {
        if (adminId == null) {
            throw new BadRequestException("Admin id is required");
        }
        return extensionRepository.findDecisionsByAdmin(adminId, status).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExtensionRequestResponse> getExtensionRequestsByBooking(Integer bookingId) {
        return extensionRepository.findByBookingId(bookingId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExtensionRequestResponse> getExtensionRequestsByUser(UUID userId) {
        return extensionRepository.findByUserId(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExtensionRequestResponse> getExtensionRequestsForBooking(
            Integer bookingId, String email, boolean isAdmin) {
        if (bookingId == null) {
            throw new BadRequestException("Booking id is required");
        }

        VenueBooking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Booking not found with id: " + bookingId));

        if (!isAdmin && (booking.getUser() == null
                || !booking.getUser().getEmail().equals(email))) {
            throw new AccessDeniedException(
                    "You are not allowed to view extensions for this booking");
        }

        return extensionRepository.findByBookingId(bookingId).stream()
                .map(this::toResponse)
                .toList();
    }

    /** Touch LAZY venue/user trước REQUIRES_NEW — session hiện tại còn mở. */
    private void touchExtensionForNotify(BookingExtensionRequest extension) {
        VenueBooking booking = extension.getBooking();
        if (booking != null && booking.getVenue() != null) {
            booking.getVenue().getName();
        }
        if (extension.getUser() != null) {
            extension.getUser().getFullName();
        } else if (booking != null && booking.getUser() != null) {
            booking.getUser().getFullName();
        }
    }

    /** Thông báo admin không được làm fail gửi yêu cầu gia hạn. */
    private void notifyAdminsNewExtensionQuietly(BookingExtensionRequest extension) {
        try {
            venueInAppNotificationService.notifyAdminsNewExtension(extension);
        } catch (Exception e) {
            log.error("[InApp] notifyAdminsNewExtension failed for extension {}: {}",
                    extension.getId(), e.getMessage());
        }
    }

    /** Thông báo giảng viên không được làm fail duyệt/từ chối. */
    private void notifyRequesterExtensionDecisionQuietly(BookingExtensionRequest extension, boolean approved) {
        try {
            venueInAppNotificationService.notifyRequesterExtensionDecision(extension, approved);
        } catch (Exception e) {
            log.error("[InApp] notifyRequesterExtensionDecision failed for extension {}: {}",
                    extension.getId(), e.getMessage());
        }
    }

    // ─── Mapper ───────────────────────────────────────────────────────────────

    private ExtensionRequestResponse toResponse(BookingExtensionRequest extension) {
        VenueBooking booking = extension.getBooking();
        Instant originalEndTime = extension.getOriginalEndTime();
        OffsetDateTime newEndTime = extension.getNewEndTime();

        return ExtensionRequestResponse.builder()
                .id(extension.getId())
                .bookingId(booking != null ? booking.getId() : null)
                .eventName(booking != null ? booking.getEventName() : null)
                .userId(extension.getUser() != null ? extension.getUser().getId() : null)
                .userEmail(extension.getUser() != null ? extension.getUser().getEmail() : null)
                .originalEndTime(originalEndTime != null
                        ? originalEndTime.atOffset(ZoneOffset.UTC) : null)
                .newEndTime(newEndTime)
                .reason(extension.getReason())
                .status(extension.getStatus())
                .decidedAt(extension.getDecidedAt())
                .decidedBy(extension.getDecidedBy())
                .adminNote(extension.getAdminNote())
                .createdAt(extension.getCreatedAt())
                .build();
    }
}
