package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowEmailType;
import com.capstone.campus_facility_management.dto.response.blacklist.BlacklistResponse;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.UserBlacklist;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.UserBlacklistRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.EmailService;
import com.capstone.campus_facility_management.service.UserBlacklistService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserBlacklistServiceImpl implements UserBlacklistService {

    private final UserBlacklistRepository blacklistRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;

    /**
     * Soft auto-blacklist threshold: when credits drop below this value the
     * user is added to the blacklist; when credits climb back (admin restores
     * a penalty) the row is removed automatically. Configurable via
     * {@code app.booking.blacklist-threshold-credits}, default 50.
     */
    @Value("${app.booking.blacklist-threshold-credits:50}")
    private int blacklistThresholdCredits;

    @Override
    public void checkNotBlacklisted(UUID userId) {
        checkNotBlacklisted(userId, "thực hiện thao tác này");
    }

    @Override
    public void checkNotBlacklisted(UUID userId, String actionLabel) {
        blacklistRepository.findActiveBlacklistByUserId(userId, Instant.now())
                .ifPresent(blacklist -> {
                    String action = actionLabel == null || actionLabel.isBlank()
                            ? "thực hiện thao tác này"
                            : actionLabel.trim();
                    throw new BadRequestException(
                            "Không thể " + action + " vì tài khoản đang nằm trong danh sách hạn chế. "
                                    + "Quyền đặt sảnh, mượn thiết bị và gia hạn đang bị tạm khóa. "
                                    + "Bạn vẫn có thể xem, hủy đơn cũ và hoàn tất việc trả tài sản. "
                                    + "Vui lòng liên hệ Admin nếu cần làm rõ."
                    );
                });
    }

    @Override
    @Transactional
    public BlacklistResponse blacklistUser(UUID userId, UUID adminId, String reason, OffsetDateTime expiresAt) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        if (blacklistRepository.findByUserId(userId).isPresent()) {
            throw new BadRequestException("User is already blacklisted");
        }

        Instant expiresAtInstant = expiresAt != null ? expiresAt.toInstant() : null;

        UserBlacklist blacklist = UserBlacklist.builder()
                .user(user)
                .reason(reason)
                .blacklistedBy(adminId)
                .expiresAt(expiresAtInstant)
                .isPermanent(expiresAt == null)
                .build();

        UserBlacklist saved = blacklistRepository.save(blacklist);
        log.info("User {} blacklisted by admin {}: {}", userId, adminId, reason);

        return toResponse(saved);
    }

    @Override
    @Transactional
    public void unblacklistUser(UUID userId) {
        UserBlacklist blacklist = blacklistRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Blacklist record not found for user: " + userId));

        blacklistRepository.delete(blacklist);
        log.info("User {} unblacklisted", userId);
    }

    @Override
    @Transactional(readOnly = true)
    public BlacklistResponse getBlacklistStatus(UUID userId) {
        return blacklistRepository.findByUserId(userId)
                .map(this::toResponse)
                .orElse(BlacklistResponse.builder()
                        .userId(userId)
                        .isBlacklisted(false)
                        .build());
    }

    @Override
    @Transactional(readOnly = true)
    public BlacklistResponse getBlacklistStatusByEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            return null;
        }
        return blacklistRepository.findByUserId(user.getId())
                .map(this::toResponse)
                .orElse(BlacklistResponse.builder()
                        .userId(user.getId())
                        .userEmail(user.getEmail())
                        .userFullName(user.getFullName())
                        .isBlacklisted(false)
                        .build());
    }

    @Override
    @Transactional(readOnly = true)
    public UUID getUserIdByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email))
                .getId();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BlacklistResponse> getAllBlacklistedUsers() {
        return blacklistRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public int processExpiredBlacklists() {
        List<UserBlacklist> expired = blacklistRepository.findExpiredBlacklists(Instant.now());
        int count = expired.size();
        blacklistRepository.deleteAll(expired);
        log.info("Processed {} expired blacklists", count);
        return count;
    }

    /**
     * Sync blacklist state with a user's credibility. Idempotent:
     * <ul>
     *   <li>credits &lt; threshold and no blacklist row → create one (system-owned, isPermanent=false)</li>
     *   <li>credits &gt;= threshold and a system-owned row exists → remove it</li>
     *   <li>admin-owned rows (blacklistedBy != null) are NOT touched — admins must remove manually</li>
     * </ul>
     */
    @Override
    @Transactional
    public void syncBlacklistOnCredibilityChange(UUID userId) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            log.warn("syncBlacklistOnCredibilityChange: user {} not found", userId);
            return;
        }

        int credits = user.getCredibilityTokens() == null ? 0 : user.getCredibilityTokens();
        boolean shouldBeBlacklisted = credits < blacklistThresholdCredits;

        Optional<UserBlacklist> existing = blacklistRepository.findByUserId(userId);

        if (existing.isEmpty() && shouldBeBlacklisted) {
            UserBlacklist row = UserBlacklist.builder()
                    .user(user)
                    .reason("Credibility dropped below " + blacklistThresholdCredits
                            + " points (current: " + credits + "). Auto-restored by system when credits climb back.")
                    .blacklistedBy(null)        // system-created, not admin
                    .isPermanent(false)         // soft: removed when credits climb back
                    .expiresAt(null)
                    .build();
            blacklistRepository.save(row);
            log.info("Auto-blacklisted user {} (credits={}, threshold={})", userId, credits, blacklistThresholdCredits);
        } else if (existing.isPresent() && !shouldBeBlacklisted) {
            UserBlacklist row = existing.get();
            if (row.getBlacklistedBy() == null) {
                blacklistRepository.delete(row);
                log.info("Auto-removed blacklist for user {} (credits climbed back to {})", userId, credits);
            } else {
                log.info("User {} credits recovered to {} but blacklist is admin-owned, leaving untouched", userId, credits);
            }
        }
    }

    @Override
    @Transactional
    public String sendWarningEmail(UUID userId, String customMessage) {
        if (customMessage == null || customMessage.isBlank()) {
            throw new BadRequestException("customMessage is required");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        Map<String, Object> model = new HashMap<>();
        model.put("customMessage", customMessage);
        model.put("currentCredits", user.getCredibilityTokens());

        emailService.sendBorrowEmail(BorrowEmailType.BLACKLIST_WARNING, user.getEmail(), model);
        log.info("Sent BLACKLIST_WARNING email to user {} ({} chars of message)", userId, customMessage.length());
        return user.getEmail();
    }

    private BlacklistResponse toResponse(UserBlacklist blacklist) {
        User user = blacklist.getUser();
        Instant now = Instant.now();
        // System-owned rows (blacklistedBy == null) are auto-managed by
        // syncBlacklistOnCredibilityChange: they exist for as long as the user's
        // credibility stays below the threshold. They intentionally have
        // isPermanent=false AND expiresAt=null, so the standard "isPermanent ||
        // expiresAt > now" check would misclassify them as inactive — both in the
        // API response and in the booking-eligibility check. Treat them as active.
        boolean isActive = blacklist.getIsPermanent()
                || blacklist.getBlacklistedBy() == null
                || (blacklist.getExpiresAt() != null && blacklist.getExpiresAt().isAfter(now));

        return BlacklistResponse.builder()
                .id(blacklist.getId())
                .userId(user.getId())
                .userEmail(user.getEmail())
                .userFullName(user.getFullName())
                .reason(blacklist.getReason())
                .blacklistedBy(blacklist.getBlacklistedBy())
                .expiresAt(blacklist.getExpiresAt() != null ? blacklist.getExpiresAt().atOffset(ZoneOffset.UTC) : null)
                .isPermanent(blacklist.getIsPermanent())
                .isBlacklisted(isActive)
                .createdAt(blacklist.getCreatedAt())
                .build();
    }
}
