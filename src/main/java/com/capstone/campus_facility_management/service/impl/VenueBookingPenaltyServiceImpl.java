package com.capstone.campus_facility_management.service.impl;

import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.entity.VenueBookingPenalty;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.repository.VenueBookingPenaltyRepository;
import com.capstone.campus_facility_management.service.VenueBookingPenaltyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class VenueBookingPenaltyServiceImpl implements VenueBookingPenaltyService {

    private final VenueBookingPenaltyRepository penaltyRepository;
    private final UserRepository userRepository;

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
    }

    @Override
    @Transactional(readOnly = true)
    public int getEffectiveCredibilityTokens(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));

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
            User user = penalty.getUser();
            user.setCredibilityTokens(user.getCredibilityTokens() + penalty.getTokensDeducted());

            penalty.setIsRestored(true);
            penalty.setRestoredAt(Instant.now());

            userRepository.save(user);
            penaltyRepository.save(penalty);

            log.info("Restored penalty for user {}: {} tokens returned, penalty ID: {}",
                    user.getId(), penalty.getTokensDeducted(), penalty.getId());

            restoredCount++;
        }

        log.info("Restored {} expired penalties", restoredCount);
        return restoredCount;
    }
}