package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.config.VenueBookingProperties;
import com.capstone.campus_facility_management.entity.BookingExtensionRequest;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.repository.BookingExtensionRequestRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.service.VenueInAppNotificationService;
import com.capstone.campus_facility_management.utils.Validators.VenueBookingValidator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Tự động duyệt/từ chối yêu cầu gia hạn sảnh sau N phút nếu admin chưa xử lý.
 *
 * <ul>
 *   <li>Chạy mỗi 1 phút</li>
 *   <li>Tìm extension PENDING đã gửi ≥ {@code extensionAutoApproveMinutes}</li>
 *   <li>Kiểm tra conflict (overlap + buffer) với các booking khác cùng sảnh</li>
 *   <li>Không conflict → APPROVE, cập nhật booking.endTime</li>
 *   <li>Có conflict → REJECT với lý do xung đột</li>
 *   <li>Gửi thông báo in-app cho người đặt sảnh</li>
 * </ul>
 */
@Component
@Slf4j
public class VenueBookingExtensionAutoApproveScheduler {

    private final BookingExtensionRequestRepository extensionRepository;
    private final VenueBookingRepository bookingRepository;
    private final VenueBookingProperties properties;
    private final VenueInAppNotificationService notificationService;
    private final Clock clock;

    public VenueBookingExtensionAutoApproveScheduler(
            BookingExtensionRequestRepository extensionRepository,
            VenueBookingRepository bookingRepository,
            VenueBookingProperties properties,
            VenueInAppNotificationService notificationService,
            Clock clock) {
        this.extensionRepository = extensionRepository;
        this.bookingRepository = bookingRepository;
        this.properties = properties;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    /** Lý do auto-reject khi có xung đột booking khác. */
    static final String REASON_CONFLICT = "Tự động từ chối: xung đột với đặt sảnh khác";
    /** Lý do auto-approve khi không có xung đột. */
    static final String REASON_AUTO_APPROVE = "Tự động duyệt sau 5 phút";

    @Scheduled(cron = "0 */1 * * * *")
    @Transactional
    public void autoApproveExtensions() {
        int autoApproveMinutes = properties.getExtensionAutoApproveMinutes();
        if (autoApproveMinutes <= 0) {
            return;
        }

        try {
            Instant now = clock.instant();
            OffsetDateTime cutoff = now.minus(autoApproveMinutes, ChronoUnit.MINUTES)
                    .atOffset(ZoneOffset.UTC);
            List<BookingExtensionRequest> pendingExtensions =
                    extensionRepository.findPendingOlderThan(
                            BookingExtensionRequest.ExtensionStatus.PENDING, cutoff);

            int approvedCount = 0;
            int rejectedCount = 0;

            for (BookingExtensionRequest extension : pendingExtensions) {
                try {
                    ProcessResult result = processOne(extension, now);
                    if (result == ProcessResult.APPROVED) approvedCount++;
                    else if (result == ProcessResult.REJECTED) rejectedCount++;
                } catch (Exception e) {
                    // Một đơn lỗi không được làm fail cả batch — lần cron sau sẽ thử lại
                    log.error("Auto-approve failed for extension {}", extension.getId(), e);
                }
            }

            if (approvedCount > 0 || rejectedCount > 0) {
                log.info("Extension auto-approve completed: {} approved, {} rejected",
                        approvedCount, rejectedCount);
            }
        } catch (Exception e) {
            log.error("Error during extension auto-approve", e);
        }
    }

    private enum ProcessResult { SKIPPED, APPROVED, REJECTED }

    private ProcessResult processOne(BookingExtensionRequest extension, Instant now) {
        VenueBooking booking = extension.getBooking();

        // Skip nếu booking không còn CONFIRMED (đã NO_SHOW / CANCELLED / COMPLETED)
        if (booking == null || booking.getStatus() != VenueBookingStatus.CONFIRMED) {
            log.debug("Auto-approve: skip extension {} — booking {} status = {}",
                    extension.getId(),
                    booking != null ? booking.getId() : "null",
                    booking != null ? booking.getStatus() : "null");
            return ProcessResult.SKIPPED;
        }

        if (booking.getVenue() == null || booking.getVenue().getId() == null) {
            log.warn("Auto-approve: skip extension {} — venue missing", extension.getId());
            return ProcessResult.SKIPPED;
        }

        // Skip nếu newEndTime đã qua
        Instant newEndTimeInstant = extension.getNewEndTime().toInstant();
        if (!newEndTimeInstant.isAfter(now)) {
            log.debug("Auto-approve: skip extension {} — newEndTime {} is in the past",
                    extension.getId(), newEndTimeInstant);
            return ProcessResult.SKIPPED;
        }

        boolean hasConflict = checkForConflict(
                booking.getStartTime(), newEndTimeInstant,
                booking.getVenue().getId(), booking.getId());

        if (hasConflict) {
            extension.setStatus(BookingExtensionRequest.ExtensionStatus.REJECTED);
            extension.setDecidedAt(now);
            extension.setAdminNote(REASON_CONFLICT);
            extensionRepository.save(extension);
            log.info("Auto-REJECTED extension {} for booking {} — conflict with other booking",
                    extension.getId(), booking.getId());
            notifyUser(extension, false);
            return ProcessResult.REJECTED;
        }

        booking.setEndTime(newEndTimeInstant);
        bookingRepository.save(booking);

        extension.setStatus(BookingExtensionRequest.ExtensionStatus.APPROVED);
        extension.setDecidedAt(now);
        extension.setAdminNote(REASON_AUTO_APPROVE);
        extensionRepository.save(extension);
        log.info("Auto-APPROVED extension {} for booking {} — endTime updated to {}",
                extension.getId(), booking.getId(), newEndTimeInstant);
        notifyUser(extension, true);
        return ProcessResult.APPROVED;
    }

    /**
     * Kiểm tra xem khoảng gia hạn mới có trùng với booking nào khác không.
     * Trả về true nếu CÓ conflict (overlap hoặc vi phạm buffer).
     */
    private boolean checkForConflict(
            Instant startTime, Instant newEndTime,
            Integer venueId, Integer excludeBookingId) {
        try {
            // validateNoOverlap ném BadRequestException nếu overlap
            VenueBookingValidator.validateNoOverlap(
                    startTime, newEndTime, venueId, bookingRepository, excludeBookingId);
            // validateBufferBetweenBookings ném BadRequestException nếu vi phạm buffer
            VenueBookingValidator.validateBufferBetweenBookings(
                    startTime, newEndTime, venueId, bookingRepository, excludeBookingId);
            return false;
        } catch (ConflictException e) {
            return true;
        }
    }

    /** Gửi thông báo in-app cho người đặt — không làm fail scheduler. */
    private void notifyUser(BookingExtensionRequest extension, boolean approved) {
        try {
            // Touch LAZY relations trước khi vào REQUIRES_NEW transaction
            VenueBooking booking = extension.getBooking();
            if (booking != null && booking.getVenue() != null) {
                booking.getVenue().getName();
            }
            if (extension.getUser() != null) {
                extension.getUser().getFullName();
            } else if (booking != null && booking.getUser() != null) {
                booking.getUser().getFullName();
            }
            notificationService.notifyRequesterExtensionDecision(extension, approved);
        } catch (Exception e) {
            log.error("Failed to send auto-approve/reject notification for extension {}: {}",
                    extension.getId(), e.getMessage());
        }
    }
}
