package com.capstone.campus_facility_management.service.impl;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.dto.request.venueBooking.ExtensionDecisionDto;
import com.capstone.campus_facility_management.dto.request.venueBooking.ExtensionRequestDto;
import com.capstone.campus_facility_management.dto.response.venueBooking.ExtensionRequestResponse;
import com.capstone.campus_facility_management.entity.BookingExtensionRequest;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.BookingExtensionRequestRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.service.BookingExtensionService;
import com.capstone.campus_facility_management.utils.Validators.VenueBookingValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingExtensionServiceImpl implements BookingExtensionService {

    private final BookingExtensionRequestRepository extensionRepository;
    private final VenueBookingRepository bookingRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public ExtensionRequestResponse submitExtensionRequest(UUID userId, Integer bookingId, ExtensionRequestDto request) {
        VenueBooking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));

        if (booking.getUser() == null || !booking.getUser().getId().equals(userId)) {
            throw new BadRequestException("You can only request extension for your own booking");
        }

        if (booking.getStatus() != VenueBookingStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed bookings can be extended");
        }

        OffsetDateTime newEndTime = request.getNewEndTime();
        Instant newEndTimeInstant = newEndTime.toInstant();
        Instant bookingEndTime = booking.getEndTime();
        
        if (newEndTime == null || !newEndTime.isAfter(OffsetDateTime.ofInstant(bookingEndTime, ZoneOffset.UTC))) {
            throw new BadRequestException("New end time must be after the current end time");
        }

        Instant startTimeInstant = booking.getStartTime();
        VenueBookingValidator.validateTimeRange(startTimeInstant, newEndTimeInstant);
        VenueBookingValidator.validateWithinOperatingHours(startTimeInstant, newEndTimeInstant);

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

        return toResponse(saved);
    }

    @Override
    @Transactional
    public ExtensionRequestResponse processExtensionRequest(UUID extensionId, UUID adminId, boolean approve, ExtensionDecisionDto decision) {
        BookingExtensionRequest extension = extensionRepository.findById(extensionId)
                .orElseThrow(() -> new ResourceNotFoundException("Extension request not found with id: " + extensionId));

        if (extension.getStatus() != BookingExtensionRequest.ExtensionStatus.PENDING) {
            throw new BadRequestException("This extension request has already been processed");
        }

        if (decision == null || decision.getNote() == null || decision.getNote().isBlank()) {
            throw new BadRequestException("Admin note is required");
        }

        Instant now = Instant.now();

        if (approve) {
            VenueBooking booking = extension.getBooking();
            OffsetDateTime newEndTime = extension.getNewEndTime();
            Instant newEndTimeInstant = newEndTime.toInstant();
            Instant startTimeInstant = booking.getStartTime();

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
        return toResponse(saved);
    }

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
    public List<ExtensionRequestResponse> getExtensionRequestsForBooking(Integer bookingId, String email, boolean isAdmin) {
        if (bookingId == null) {
            throw new BadRequestException("Booking id is required");
        }

        VenueBooking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));

        if (!isAdmin && (booking.getUser() == null || !booking.getUser().getEmail().equals(email))) {
            throw new AccessDeniedException(
                    "You are not allowed to view extensions for this booking");
        }

        return extensionRepository.findByBookingId(bookingId).stream()
                .map(this::toResponse)
                .toList();
    }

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
                .originalEndTime(originalEndTime != null ? originalEndTime.atOffset(ZoneOffset.UTC) : null)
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
