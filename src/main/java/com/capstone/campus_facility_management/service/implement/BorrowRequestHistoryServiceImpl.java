package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowRequestHistoryAction;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowRequestHistoryResponse;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestHistory;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.BorrowRequestHistoryRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.BorrowRequestHistoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowRequestHistoryServiceImpl implements BorrowRequestHistoryService {

    private final BorrowRequestHistoryRepository historyRepository;
    private final BorrowRequestRepository borrowRequestRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public void record(BorrowRequest request,
                       BorrowRequestHistoryAction action,
                       BorrowStatus fromStatus,
                       BorrowStatus toStatus,
                       UUID actorId,
                       String description) {
        if (request == null || request.getId() == null || action == null) {
            return;
        }

        UUID resolvedActor = actorId != null ? actorId : resolveActorFromSecurityContext();

        BorrowRequestHistory entry = BorrowRequestHistory.builder()
                .borrowRequestId(request.getId())
                .action(action)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .actorId(resolvedActor)
                .description(description)
                .build();

        historyRepository.save(entry);
        log.debug("Borrow history recorded: request={}, action={}, {} → {}",
                request.getId(), action, fromStatus, toStatus);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BorrowRequestHistoryResponse> getHistory(UUID borrowRequestId, Pageable pageable) {
        if (!borrowRequestRepository.existsById(borrowRequestId)) {
            throw new ResourceNotFoundException("Borrow request not found: " + borrowRequestId);
        }

        Page<BorrowRequestHistory> page =
                historyRepository.findByBorrowRequestIdOrderByCreatedAtDesc(borrowRequestId, pageable);

        List<UUID> actorIds = page.getContent().stream()
                .map(BorrowRequestHistory::getActorId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<UUID, User> actors = actorIds.isEmpty()
                ? Map.of()
                : userRepository.findAllById(actorIds).stream()
                        .collect(Collectors.toMap(User::getId, u -> u));

        return page.map(h -> {
            User actor = h.getActorId() != null ? actors.get(h.getActorId()) : null;
            return BorrowRequestHistoryResponse.builder()
                    .id(h.getId())
                    .borrowRequestId(h.getBorrowRequestId())
                    .action(h.getAction())
                    .fromStatus(h.getFromStatus())
                    .toStatus(h.getToStatus())
                    .actorId(h.getActorId())
                    .actorEmail(actor != null ? actor.getEmail() : null)
                    .description(h.getDescription())
                    .createdAt(h.getCreatedAt())
                    .build();
        });
    }

    private UUID resolveActorFromSecurityContext() {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth == null || !auth.isAuthenticated() || auth.getName() == null) {
                return null;
            }
            String email = auth.getName();
            if ("anonymousUser".equalsIgnoreCase(email)) {
                return null;
            }
            return userRepository.findByEmail(email).map(User::getId).orElse(null);
        } catch (Exception e) {
            return null;
        }
    }
}
