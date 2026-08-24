package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.EquipmentBorrowPenalty;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentBorrowPenaltyRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.EquipmentBorrowPenaltyService;
import com.capstone.campus_facility_management.service.UserBlacklistService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class EquipmentBorrowPenaltyServiceImpl implements EquipmentBorrowPenaltyService {

    private static final String REASON_PREFIX_NOT_COLLECTED = "NOT_COLLECTED:";
    private static final String REASON_PREFIX_OVERDUE = "OVERDUE:";

    private final EquipmentBorrowPenaltyRepository penaltyRepository;
    private final UserRepository userRepository;
    private final BorrowRequestRepository borrowRequestRepository;
    private final UserBlacklistService blacklistService;

    /**
     * Maximum tokens allowed in penalties before blocking new borrow requests.
     */
    @Value("${app.borrow.max-penalty-tokens-block:30}")
    private int maxPenaltyTokensToBlock;

    /**
     * Số tokens bị trừ khi NOT_COLLECTED hoặc OVERDUE.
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
        Integer activePenaltyTokens = penaltyRepository.sumActivePenaltyTokens(userId);

        if (activePenaltyTokens != null && activePenaltyTokens >= maxPenaltyTokensToBlock) {
            throw new BadRequestException(
                    "Bạn không thể tạo đơn mượn mới vì đang có quá nhiều điểm vi phạm. "
                            + "Điểm không tự khôi phục theo thời gian. Vui lòng liên hệ Admin để được xem xét từng vi phạm; "
                            + "điểm chỉ được cộng lại khi Admin chấp nhận khôi phục."
            );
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

        // Policy 2026-07-29: sync blacklist with the new credibility value.
        blacklistService.syncBlacklistOnCredibilityChange(user.getId());
    }

    @Override
    @Transactional
    public void applyNotCollectedPenalty(UUID userId, UUID borrowRequestId) {
        applyTypedPenalty(
                userId,
                borrowRequestId,
                REASON_PREFIX_NOT_COLLECTED,
                "NOT_COLLECTED: Không nhận thiết bị đúng giờ. Request ID: %s, Sự kiện: %s");
    }

    @Override
    @Transactional
    public void applyOverduePenalty(UUID userId, UUID borrowRequestId) {
        applyTypedPenalty(
                userId,
                borrowRequestId,
                REASON_PREFIX_OVERDUE,
                "OVERDUE: Không trả thiết bị đúng hạn. Request ID: %s, Sự kiện: %s");
    }

    private void applyTypedPenalty(UUID userId, UUID borrowRequestId, String reasonPrefix, String reasonFormat) {
        if (penaltyRepository.existsActiveByBorrowRequestIdAndReasonPrefix(borrowRequestId, reasonPrefix)) {
            log.debug("{} penalty already applied for borrow request {}", reasonPrefix, borrowRequestId);
            return;
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found with id: " + userId));

        BorrowRequest borrowRequest = borrowRequestRepository.findById(borrowRequestId)
                .orElseThrow(() -> new IllegalArgumentException("Borrow request not found with id: " + borrowRequestId));

        String reason = String.format(reasonFormat, borrowRequestId, borrowRequest.getEventPurpose());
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
}
