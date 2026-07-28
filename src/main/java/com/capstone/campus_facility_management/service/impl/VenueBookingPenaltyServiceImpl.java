package com.capstone.campus_facility_management.service.impl;

import com.capstone.campus_facility_management.dto.response.penalty.PenaltyResponse;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.entity.VenueBookingPenalty;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.repository.VenueBookingPenaltyRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.service.UserBlacklistService;
import com.capstone.campus_facility_management.service.VenueBookingPenaltyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class VenueBookingPenaltyServiceImpl implements VenueBookingPenaltyService {

    private final VenueBookingPenaltyRepository penaltyRepository;
    private final UserRepository userRepository;
    private final VenueBookingRepository venueBookingRepository;
    private final UserBlacklistService blacklistService;

    /**
     * Số tokens bị trừ khi NO_SHOW.
     */
    @Value("${app.booking.penalty-tokens:10}")
    private int penaltyTokens;

    /**
     * Thời gian hiệu lực của penalty (ngày).
     */
    @Value("${app.booking.penalty-validity-days:30}")
    private int penaltyValidityDays;

    @Override
    @Transactional
    public void applyPenalty(User user, VenueBooking venueBooking, int tokensToDeduct, String reason, Instant expiresAt) {
        if (tokensToDeduct <= 0) {
            throw new IllegalArgumentException("Tokens to deduct must be positive");
        }
        if (expiresAt == null || expiresAt.isBefore(Instant.now())) {
            throw new IllegalArgumentException("Expiry time must be in the future");
        }

        VenueBookingPenalty penalty = VenueBookingPenalty.builder()
                .user(user)
                .venueBooking(venueBooking)
                .tokensDeducted(tokensToDeduct)
                .reason(reason)
                .expiresAt(expiresAt)
                .isRestored(false)
                .build();

        penaltyRepository.save(penalty);

        user.setCredibilityTokens(user.getCredibilityTokens() - tokensToDeduct);
        userRepository.save(user);

        log.info("Applied penalty to user {}: {} tokens deducted, reason: {}, expires: {}",
                user.getId(), tokensToDeduct, reason, expiresAt);

        // Policy 2026-07-29: sync blacklist with the new credibility value.
        blacklistService.syncBlacklistOnCredibilityChange(user.getId());
    }

    @Override
    @Transactional
    public void applyNoShowPenalty(UUID userId, Integer bookingId, long lateMinutes) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        VenueBooking booking = venueBookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));

        String reason = String.format(
                "NO_SHOW: Không check-in trong vòng %d phút sau giờ bắt đầu sự kiện. Booking ID: %d, Sự kiện: %s",
                lateMinutes, bookingId, booking.getEventName()
        );

        Instant expiresAt = Instant.now().plus(penaltyValidityDays, ChronoUnit.DAYS);

        applyPenalty(user, booking, penaltyTokens, reason, expiresAt);
    }

    @Override
    @Transactional(readOnly = true)
    public int getEffectiveCredibilityTokens(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));

        return user.getCredibilityTokens();
    }

    @Override
    @Transactional(readOnly = true)
    public int getEffectiveCredibilityTokensByEmail(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));

        return user.getCredibilityTokens();
    }

    @Override
    @Transactional
    public int restoreExpiredPenalties() {
        List<VenueBookingPenalty> expiredPenalties = penaltyRepository.findExpiredUnrestoredPenalties(Instant.now());

        if (expiredPenalties.isEmpty()) {
            return 0;
        }

        int restoredCount = 0;
        for (VenueBookingPenalty penalty : expiredPenalties) {
            restoreInternal(penalty);
            restoredCount++;
        }

        log.info("Restored {} expired penalties", restoredCount);
        return restoredCount;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PenaltyResponse> getActivePenaltiesByUser(UUID userId) {
        return penaltyRepository.findActivePenaltiesByUserId(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PenaltyResponse> getAllPenalties() {
        return penaltyRepository.findAllOrderByCreatedAtDesc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public PenaltyResponse restorePenaltyById(UUID penaltyId) {
        VenueBookingPenalty penalty = penaltyRepository.findById(penaltyId)
                .orElseThrow(() -> new IllegalArgumentException("Penalty not found: " + penaltyId));

        if (Boolean.TRUE.equals(penalty.getIsRestored())) {
            throw new IllegalStateException("Penalty already restored: " + penaltyId);
        }

        restoreInternal(penalty);
        log.info("Manually restored penalty {}", penaltyId);
        return toResponse(penalty);
    }

    private void restoreInternal(VenueBookingPenalty penalty) {
        User user = penalty.getUser();
        user.setCredibilityTokens(user.getCredibilityTokens() + penalty.getTokensDeducted());

        penalty.setIsRestored(true);
        penalty.setRestoredAt(Instant.now());

        userRepository.save(user);
        penaltyRepository.save(penalty);

        // Policy 2026-07-29: sync blacklist with the new credibility value.
        // If credits climb back above the threshold, the system-owned blacklist row is removed.
        blacklistService.syncBlacklistOnCredibilityChange(user.getId());
    }

    private PenaltyResponse toResponse(VenueBookingPenalty p) {
        User user = p.getUser();
        VenueBooking booking = p.getVenueBooking();
        return PenaltyResponse.builder()
                .id(p.getId())
                .userId(user != null ? user.getId() : null)
                .userEmail(user != null ? user.getEmail() : null)
                .bookingId(booking != null ? booking.getId() : null)
                .tokensDeducted(p.getTokensDeducted())
                .reason(p.getReason())
                .expiresAt(p.getExpiresAt())
                .isRestored(p.getIsRestored())
                .restoredAt(p.getRestoredAt())
                .createdAt(p.getCreatedAt())
                .build();
    }
}