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
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
@Slf4j
public class VenueBookingPenaltyServiceImpl implements VenueBookingPenaltyService {

    /** Trần điểm uy tín — comment cột + FE MAX_CREDIBILITY_TOKENS. Restore không được vượt. */
    static final int MAX_CREDIBILITY_TOKENS = 100;

    private final VenueBookingPenaltyRepository penaltyRepository;
    private final EquipmentBorrowPenaltyRepository equipmentBorrowPenaltyRepository;
    private final UserRepository userRepository;
    private final VenueBookingRepository venueBookingRepository;
    private final UserBlacklistService blacklistService;

    /**
     * Số tokens bị trừ khi vắng mặt.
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

        // Sàn 0 — trước đây trừ trần, user 5 token trừ 10 → âm.
        user.setCredibilityTokens(clampCredibility(user.getCredibilityTokens() - tokensToDeduct));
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

        // Booking 17/28 từng bị 2 row cùng giây (code cũ "Vắng mặt" + code mới, hoặc 2 instance).
        // Tính cả row đã restore — không phạt lại cùng một buổi vắng mặt.
        if (penaltyRepository.existsByVenueBooking_Id(bookingId)) {
            log.info("Bỏ qua phạt no-show trùng cho booking {}", bookingId);
            return;
        }

        String reason = String.format(
                "NO_SHOW: Không check-in trong thời gian cho phép. Ghi nhận sau %d phút. Booking ID: %d, Sự kiện: %s",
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

    /**
     * {@inheritDoc}
     *
     * <p><b>Sửa 18/08/2026:</b> trước đây chỉ đọc {@code venue_booking_penalties},
     * nên mọi vi phạm mượn thiết bị (kể cả bản ghi do chính
     * {@link #adminDeductPenalty} tạo ra với {@code type = BORROW}) không bao giờ
     * xuất hiện ở màn admin. Hệ quả nhìn thấy được: tổng điểm bị trừ liệt kê trên
     * UI nhỏ hơn {@code user.credibilityTokens} thực tế đúng bằng phần thiết bị,
     * và admin không có cách nào khôi phục những bản ghi đó.</p>
     */
    @Override
    @Transactional(readOnly = true)
    public List<PenaltyResponse> getActivePenaltiesByUser(UUID userId) {
        Stream<PenaltyResponse> venue = penaltyRepository.findActivePenaltiesByUserId(userId)
                .stream()
                .map(this::toResponse);

        Stream<PenaltyResponse> borrow = equipmentBorrowPenaltyRepository
                .findActivePenaltiesByUserId(userId)
                .stream()
                .map(p -> toBorrowPenaltyResponse(p, p.getUser()));

        return Stream.concat(venue, borrow)
                .sorted(Comparator.comparing(
                        PenaltyResponse::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    /**
     * {@inheritDoc}
     *
     * <p>Gộp cả hai bảng vì cùng một lý do như {@link #getActivePenaltiesByUser}
     * — xem ghi chú ở đó.</p>
     */
    @Override
    @Transactional(readOnly = true)
    public List<PenaltyResponse> getAllPenalties() {
        Stream<PenaltyResponse> venue = penaltyRepository.findAllOrderByCreatedAtDesc()
                .stream()
                .map(this::toResponse);

        Stream<PenaltyResponse> borrow = equipmentBorrowPenaltyRepository
                .findAllOrderByCreatedAtDesc()
                .stream()
                .map(p -> toBorrowPenaltyResponse(p, p.getUser()));

        return Stream.concat(venue, borrow)
                .sorted(Comparator.comparing(
                        PenaltyResponse::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    /**
     * {@inheritDoc}
     *
     * <p>{@code penaltyId} có thể nằm ở một trong hai bảng — tra venue trước,
     * không thấy thì tra borrow. Trước 18/08/2026 chỉ tra venue nên bấm Khôi phục
     * trên một vi phạm thiết bị luôn báo "Penalty not found".</p>
     */
    @Override
    @Transactional
    public PenaltyResponse restorePenaltyById(UUID penaltyId) {
        VenueBookingPenalty venuePenalty = penaltyRepository.findById(penaltyId).orElse(null);
        if (venuePenalty != null) {
            if (Boolean.TRUE.equals(venuePenalty.getIsRestored())) {
                throw new IllegalStateException("Penalty already restored: " + penaltyId);
            }
            restoreInternal(venuePenalty);
            log.info("Manually restored venue penalty {}", penaltyId);
            return toResponse(venuePenalty);
        }

        EquipmentBorrowPenalty borrowPenalty = equipmentBorrowPenaltyRepository.findById(penaltyId)
                .orElseThrow(() -> new IllegalArgumentException("Penalty not found: " + penaltyId));

        if (Boolean.TRUE.equals(borrowPenalty.getIsRestored())) {
            throw new IllegalStateException("Penalty already restored: " + penaltyId);
        }

        restoreBorrowInternal(borrowPenalty);
        log.info("Manually restored borrow penalty {}", penaltyId);
        return toBorrowPenaltyResponse(borrowPenalty, borrowPenalty.getUser());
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

            user.setCredibilityTokens(clampCredibility(user.getCredibilityTokens() - tokens));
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

            user.setCredibilityTokens(clampCredibility(user.getCredibilityTokens() - tokens));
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
                .type(PenaltyType.BORROW)
                .bookingId(null) // borrow penalty không có bookingId — field dùng cho venue
                .tokensDeducted(p.getTokensDeducted())
                .reason(p.getReason())
                .expiresAt(p.getExpiresAt())
                .isRestored(p.getIsRestored())
                .restoredAt(p.getRestoredAt())
                .createdAt(p.getCreatedAt())
                .build();
    }

    /**
     * Trả điểm cho một vi phạm mượn thiết bị — bản sao của {@link #restoreInternal}
     * cho bảng {@code equipment_borrow_penalties}.
     */
    private void restoreBorrowInternal(EquipmentBorrowPenalty penalty) {
        User user = penalty.getUser();
        // Trần 100 — trước đây 100 + restore phạt kép = 110 (huy@fe.edu.vn).
        user.setCredibilityTokens(clampCredibility(user.getCredibilityTokens() + penalty.getTokensDeducted()));

        penalty.setIsRestored(true);
        penalty.setRestoredAt(Instant.now());

        userRepository.save(user);
        equipmentBorrowPenaltyRepository.save(penalty);

        // Điểm tăng trở lại có thể vượt ngưỡng → gỡ danh sách đen do hệ thống tạo.
        blacklistService.syncBlacklistOnCredibilityChange(user.getId());
    }

    private void restoreInternal(VenueBookingPenalty penalty) {
        User user = penalty.getUser();
        // Trần 100 — trước đây 100 + restore phạt kép = 110 (huy@fe.edu.vn).
        user.setCredibilityTokens(clampCredibility(user.getCredibilityTokens() + penalty.getTokensDeducted()));

        penalty.setIsRestored(true);
        penalty.setRestoredAt(Instant.now());

        userRepository.save(user);
        penaltyRepository.save(penalty);

        // Policy 2026-07-29: sync blacklist with the new credibility value.
        // If credits climb back above the threshold, the system-owned blacklist row is removed.
        blacklistService.syncBlacklistOnCredibilityChange(user.getId());
    }

    /** Kẹp điểm uy tín trong [0, 100]. Null / âm → 0. */
    static int clampCredibility(Integer tokens) {
        int value = tokens == null ? 0 : tokens;
        return Math.max(0, Math.min(MAX_CREDIBILITY_TOKENS, value));
    }

    private PenaltyResponse toResponse(VenueBookingPenalty p) {
        User user = p.getUser();
        VenueBooking booking = p.getVenueBooking();
        return PenaltyResponse.builder()
                .id(p.getId())
                .userId(user != null ? user.getId() : null)
                .userEmail(user != null ? user.getEmail() : null)
                .type(PenaltyType.VENUE)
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
