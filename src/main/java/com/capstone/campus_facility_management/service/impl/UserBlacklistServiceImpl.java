package com.capstone.campus_facility_management.service.impl;

import com.capstone.campus_facility_management.dto.request.blacklist.BlacklistUserRequest;
import com.capstone.campus_facility_management.dto.response.blacklist.BlacklistResponse;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.UserBlacklist;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.UserBlacklistRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.UserBlacklistService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
public class UserBlacklistServiceImpl implements UserBlacklistService {

    private final UserBlacklistRepository blacklistRepository;
    private final UserRepository userRepository;

    @Override
    public void checkNotBlacklisted(UUID userId) {
        blacklistRepository.findActiveBlacklistByUserId(userId, Instant.now())
                .ifPresent(blacklist -> {
                    throw new BadRequestException(
                            "Tài khoản của bạn đã bị chặn do vi phạm nghiêm trọng. " +
                            "Vui lòng liên hệ quản trị viên để được hỗ trợ."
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

    private BlacklistResponse toResponse(UserBlacklist blacklist) {
        User user = blacklist.getUser();
        Instant now = Instant.now();
        boolean isActive = blacklist.getIsPermanent() || 
                (blacklist.getExpiresAt() != null && blacklist.getExpiresAt().isAfter(now));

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
