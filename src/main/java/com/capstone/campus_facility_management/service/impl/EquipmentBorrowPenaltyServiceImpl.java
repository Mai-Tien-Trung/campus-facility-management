package com.capstone.campus_facility_management.service.impl;

import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.EquipmentBorrowPenalty;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentBorrowPenaltyRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.EquipmentBorrowPenaltyService;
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
public class EquipmentBorrowPenaltyServiceImpl implements EquipmentBorrowPenaltyService {

    private final EquipmentBorrowPenaltyRepository penaltyRepository;
    private final UserRepository userRepository;
    private final BorrowRequestRepository borrowRequestRepository;

    /**
     * Maximum tokens allowed in penalties before blocking new borrow requests.
     */
    @Value("${app.borrow.max-penalty-tokens-block:30}")
    private int maxPenaltyTokensToBlock;

    /**
     * Số tokens bị trừ khi NOT_COLLECTED.
     */
    @Value("${app.borrow.penalty-tokens:10}")
    private int penaltyTokens;

    /**
     * Thời gian hiệu lực của penalty (ngày).
     */
    @Value("${app.borrow.penalty-validity-days:30}")
    private int penaltyValidityDays;

    @Override
    public void checkBorrowEligibility(UUID userId) {
        int activePenaltyTokens = penaltyRepository.sumActivePenaltyTokens(userId);
        
        if (activePenaltyTokens >= maxPenaltyTokensToBlock) {
            throw new BadRequestException(
                    String.format("Bạn không thể tạo đơn mượn mới do có quá nhiều vi phạm chưa hết hạn. "
                                    + "Vui lòng liên hệ quản trị viên hoặc đợi %d ngày để điểm tín nhiệm được khôi phục.",
                            penaltyValidityDays));
        }
    }

    @Override
    @Transactional
    public void applyPenalty(User user, BorrowRequest borrowRequest, int tokensToDeduct, String reason, Instant expiresAt) {
        if (tokensToDeduct <= 0) {
            throw new IllegalArgumentException("Tokens to deduct must be positive");
        }
        if (expiresAt == null || expiresAt.isBefore(Instant.now())) {
            throw new IllegalArgumentException("Expiry time must be in the future");
        }

        EquipmentBorrowPenalty penalty = EquipmentBorrowPenalty.builder()
                .user(user)
                .borrowRequest(borrowRequest)
                .tokensDeducted(tokensToDeduct)
                .reason(reason)
                .expiresAt(expiresAt)
                .isRestored(false)
                .build();

        penaltyRepository.save(penalty);

        user.setCredibilityTokens(Math.max(0, user.getCredibilityTokens() - tokensToDeduct));
        userRepository.save(user);

        log.info("Applied equipment borrow penalty to user {}: {} tokens deducted, reason: {}, expires: {}",
                user.getId(), tokensToDeduct, reason, expiresAt);
    }

    @Override
    @Transactional
    public void applyNotCollectedPenalty(UUID userId, UUID borrowRequestId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found with id: " + userId));

        BorrowRequest borrowRequest = borrowRequestRepository.findById(borrowRequestId)
                .orElseThrow(() -> new IllegalArgumentException("Borrow request not found with id: " + borrowRequestId));

        String reason = String.format(
                "NOT_COLLECTED: Không nhận thiết bị đúng giờ. Request ID: %s, Sự kiện: %s",
                borrowRequestId, borrowRequest.getEventPurpose()
        );

        Instant expiresAt = Instant.now().plus(penaltyValidityDays, ChronoUnit.DAYS);

        applyPenalty(user, borrowRequest, penaltyTokens, reason, expiresAt);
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
    public int getActivePenaltyTokens(UUID userId) {
        Integer sum = penaltyRepository.sumActivePenaltyTokens(userId);
        return sum != null ? sum : 0;
    }

    @Override
    @Transactional
    public int restoreExpiredPenalties() {
        List<EquipmentBorrowPenalty> expiredPenalties = penaltyRepository.findExpiredUnrestoredPenalties(Instant.now());

        if (expiredPenalties.isEmpty()) {
            return 0;
        }

        int restoredCount = 0;
        for (EquipmentBorrowPenalty penalty : expiredPenalties) {
            User user = penalty.getUser();
            user.setCredibilityTokens(user.getCredibilityTokens() + penalty.getTokensDeducted());

            penalty.setIsRestored(true);
            penalty.setRestoredAt(Instant.now());

            userRepository.save(user);
            penaltyRepository.save(penalty);
            restoredCount++;
        }

        log.info("Restored {} expired equipment borrow penalties", restoredCount);
        return restoredCount;
    }
}
