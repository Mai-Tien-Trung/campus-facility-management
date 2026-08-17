package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.dto.request.penalty.PenaltyType;
import com.capstone.campus_facility_management.dto.response.penalty.PenaltyResponse;
import com.capstone.campus_facility_management.entity.EquipmentBorrowPenalty;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.entity.VenueBookingPenalty;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.EquipmentBorrowPenaltyRepository;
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
    private final EquipmentBorrowPenaltyRepository equipmentBorrowPenaltyRepository;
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

    @Override
    @Transactional
    public PenaltyResponse adminDeductPenalty(UUID userId, int tokens, String reason, PenaltyType type, Instant expiresAt) {
        if (tokens <= 0) {
            throw new IllegalArgumentException("Tokens to deduct must be positive");
        }
        if (expiresAt == null || expiresAt.isBefore(Instant.now())) {
            throw new IllegalArgumentException("Expiry time must be in the future");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Reason must not be blank");
        }
        if (type == null) {
            throw new IllegalArgumentException("Penalty type must not be null");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        // Tag reason so DB row has a hint of who applied it (FE tự tiền tố nhưng BE
        // bảo vệ thêm — đề phòng script test hoặc admin tool gọi thẳng vào BE).
        String taggedReason = "ADMIN_DEDUCT: " + reason.trim();

        if (type == PenaltyType.VENUE) {
            VenueBookingPenalty penalty = VenueBookingPenalty.builder()
                    .user(user)
                    .venueBooking(null) // Manual deduction — không gắn với booking cụ thể
                    .tokensDeducted(tokens)
                    .reason(taggedReason)
                    .expiresAt(expiresAt)
                    .isRestored(false)
                    .build();
            penaltyRepository.save(penalty);

            user.setCredibilityTokens(Math.max(0, user.getCredibilityTokens() - tokens));
            userRepository.save(user);

            blacklistService.syncBlacklistOnCredibilityChange(user.getId());
            log.info("Admin manual deduction (VENUE) applied to user {}: {} tokens, reason: {}",
                    userId, tokens, reason);
            return toResponse(penalty);
        } else {
            // BORROW: insert vào equipment_borrow_penalties, không kèm borrowRequest.
            // amount = tokens, reason = taggedReason, expiresAt = expiresAt.
            // Internal helper dùng các field private của borrow service — nhưng borrow
            // service chỉ có applyPenalty(user, borrowRequest, ...). Vì borrowRequest là
            // ManyToOne nullable mà create row trực tiếp qua repo cũng OK, và tránh null
            // borrowRequest qua helper bị throw, ta build row trực tiếp ở đây.
            EquipmentBorrowPenalty penalty = EquipmentBorrowPenalty.builder()
                    .user(user)
                    .borrowRequest(null)
                    .tokensDeducted(tokens)
                    .reason(taggedReason)
                    .expiresAt(expiresAt)
                    .isRestored(false)
                    .build();
            equipmentBorrowPenaltyRepository.save(penalty);

            user.setCredibilityTokens(Math.max(0, user.getCredibilityTokens() - tokens));
            userRepository.save(user);

            // Có thể gọi qua borrow service nhưng sẽ trigger một lần deduct thứ hai
            // (double-deduct). Gọi trực tiếp syncBlacklist ở đây cho đúng.
            blacklistService.syncBlacklistOnCredibilityChange(user.getId());
            log.info("Admin manual deduction (BORROW) applied to user {}: {} tokens, reason: {}",
                    userId, tokens, reason);
            return toBorrowPenaltyResponse(penalty, user);
        }
    }

    private PenaltyResponse toBorrowPenaltyResponse(EquipmentBorrowPenalty p, User user) {
        return PenaltyResponse.builder()
                .id(p.getId())
                .userId(user != null ? user.getId() : null)
                .userEmail(user != null ? user.getEmail() : null)
                .bookingId(null) // borrow penalty không có bookingId — field dùng cho venue
                .tokensDeducted(p.getTokensDeducted())
                .reason(p.getReason())
                .expiresAt(p.getExpiresAt())
                .isRestored(p.getIsRestored())
                .restoredAt(p.getRestoredAt())
                .createdAt(p.getCreatedAt())
                .build();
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