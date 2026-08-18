package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowerIncidentType;
import com.capstone.campus_facility_management.dto.response.incident.BorrowerIncidentResponse;
import com.capstone.campus_facility_management.dto.response.incident.BorrowerIncidentSummaryResponse;
import com.capstone.campus_facility_management.repository.projection.BorrowerIncidentSummaryProjection;
import com.capstone.campus_facility_management.entity.BorrowDetailSku;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.BorrowerIncident;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.BorrowerIncidentRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.BorrowerIncidentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowerIncidentServiceImpl implements BorrowerIncidentService {

    private final BorrowerIncidentRepository incidentRepository;
    private final BorrowRequestRepository borrowRequestRepository;
    private final UserRepository userRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentSkuRepository skuRepository;

    // ─────────────────────────────────────────────────────────────────────────
    // Ghi nhận sự cố
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void recordNotCollected(BorrowRequest borrowRequest, UUID createdBy) {
        UUID requestId = borrowRequest.getId();

        // Idempotency: một đơn chỉ có một NOT_COLLECTED
        if (incidentRepository.existsByBorrowRequestIdAndType(requestId, BorrowerIncidentType.NOT_COLLECTED)) {
            log.debug("NOT_COLLECTED incident already exists for borrow request {}", requestId);
            return;
        }

        int totalQuantity = borrowRequest.getDetails().stream()
                .filter(d -> d.isConfirmedByAdmin() && !d.isDisapprovedByAdmin())
                .mapToInt(BorrowRequestDetail::getRequestedQuantity)
                .sum();

        String description = String.format(
                "Người mượn không đến nhận thiết bị cho đơn \"%s\". Tổng số lượng: %d.",
                borrowRequest.getEventPurpose(), totalQuantity);

        BorrowerIncident incident = BorrowerIncident.builder()
                .userId(borrowRequest.getRequesterId())
                .borrowRequestId(requestId)
                .type(BorrowerIncidentType.NOT_COLLECTED)
                .quantity(Math.max(1, totalQuantity))
                .description(description)
                .occurredAt(OffsetDateTime.now())
                .createdBy(createdBy)
                .build();

        incidentRepository.save(incident);
        log.info("NOT_COLLECTED incident recorded for borrower={}, borrowRequest={}",
                borrowRequest.getRequesterId(), requestId);
    }

    @Override
    @Transactional
    public void recordOverdue(BorrowRequest borrowRequest) {
        UUID requestId = borrowRequest.getId();

        // Idempotency: một đơn chỉ có một OVERDUE
        if (incidentRepository.existsByBorrowRequestIdAndType(requestId, BorrowerIncidentType.OVERDUE)) {
            log.debug("OVERDUE incident already exists for borrow request {}", requestId);
            return;
        }

        int totalOutstanding = borrowRequest.getDetails().stream()
                .filter(d -> d.isConfirmedByAdmin() && !d.isDisapprovedByAdmin()
                        && !d.isReturnConfirmedByAdmin())
                .mapToInt(BorrowRequestDetail::effectiveOutstandingQuantity)
                .sum();

        OffsetDateTime overdueAt = borrowRequest.getOverdueAt() != null
                ? borrowRequest.getOverdueAt()
                : OffsetDateTime.now();

        String description = String.format(
                "Đơn \"%s\" quá hạn trả. Ngày hẹn trả: %s. Số lượng chưa trả: %d.",
                borrowRequest.getEventPurpose(),
                borrowRequest.getExpectedReturnDate(),
                totalOutstanding);

        BorrowerIncident incident = BorrowerIncident.builder()
                .userId(borrowRequest.getRequesterId())
                .borrowRequestId(requestId)
                .type(BorrowerIncidentType.OVERDUE)
                .quantity(Math.max(1, totalOutstanding))
                .description(description)
                .occurredAt(overdueAt)
                .createdBy(null) // scheduler-triggered
                .build();

        incidentRepository.save(incident);
        log.info("OVERDUE incident recorded for borrower={}, borrowRequest={}",
                borrowRequest.getRequesterId(), requestId);
    }

    @Override
    @Transactional
    public void recordDamagedFromSerial(BorrowRequest borrowRequest, BorrowRequestDetail detail,
                                         BorrowDetailSku detailSku, UUID createdBy) {
        UUID detailId = detail.getId();
        UUID skuId = detailSku.getEquipmentSku() != null ? detailSku.getEquipmentSku().getId() : null;

        // Idempotency: một SKU chỉ có một DAMAGED per detail
        if (skuId != null && incidentRepository.existsByBorrowRequestDetailIdAndSkuIdAndType(
                detailId, skuId, BorrowerIncidentType.DAMAGED)) {
            log.debug("DAMAGED incident already exists for detail={}, sku={}", detailId, skuId);
            return;
        }

        String skuCode = detailSku.getEquipmentSku() != null
                ? detailSku.getEquipmentSku().getSkuCode()
                : null;

        String description = String.format(
                "Thiết bị \"%s\"%s bị hỏng. Đơn mượn: \"%s\".",
                detail.getEquipment().getName(),
                skuCode != null ? " (SKU: " + skuCode + ")" : "",
                borrowRequest.getEventPurpose());

        BorrowerIncident incident = BorrowerIncident.builder()
                .userId(borrowRequest.getRequesterId())
                .borrowRequestId(borrowRequest.getId())
                .borrowRequestDetailId(detailId)
                .equipmentId(detail.getEquipment().getId())
                .skuId(skuId)
                .type(BorrowerIncidentType.DAMAGED)
                .quantity(1)
                .description(description)
                .occurredAt(OffsetDateTime.now())
                .createdBy(createdBy)
                .build();

        incidentRepository.save(incident);
        log.info("DAMAGED incident recorded for borrower={}, detail={}, sku={}",
                borrowRequest.getRequesterId(), detailId, skuId);
    }

    @Override
    @Transactional
    public void recordLostFromSerial(BorrowRequest borrowRequest, BorrowRequestDetail detail,
                                      BorrowDetailSku detailSku, UUID createdBy) {
        UUID detailId = detail.getId();
        UUID skuId = detailSku.getEquipmentSku() != null ? detailSku.getEquipmentSku().getId() : null;

        // Idempotency: một SKU chỉ có một LOST per detail
        if (skuId != null && incidentRepository.existsByBorrowRequestDetailIdAndSkuIdAndType(
                detailId, skuId, BorrowerIncidentType.LOST)) {
            log.debug("LOST incident already exists for detail={}, sku={}", detailId, skuId);
            return;
        }

        String skuCode = detailSku.getEquipmentSku() != null
                ? detailSku.getEquipmentSku().getSkuCode()
                : null;

        String description = String.format(
                "Thiết bị \"%s\"%s bị mất. Đơn mượn: \"%s\".",
                detail.getEquipment().getName(),
                skuCode != null ? " (SKU: " + skuCode + ")" : "",
                borrowRequest.getEventPurpose());

        BorrowerIncident incident = BorrowerIncident.builder()
                .userId(borrowRequest.getRequesterId())
                .borrowRequestId(borrowRequest.getId())
                .borrowRequestDetailId(detailId)
                .equipmentId(detail.getEquipment().getId())
                .skuId(skuId)
                .type(BorrowerIncidentType.LOST)
                .quantity(1)
                .description(description)
                .occurredAt(OffsetDateTime.now())
                .createdBy(createdBy)
                .build();

        incidentRepository.save(incident);
        log.info("LOST incident recorded for borrower={}, detail={}, sku={}",
                borrowRequest.getRequesterId(), detailId, skuId);
    }

    @Override
    @Transactional
    public void recordDamagedFromQuantity(BorrowRequest borrowRequest, BorrowRequestDetail detail,
                                           int quantity, UUID createdBy) {
        if (quantity <= 0) return;

        String description = String.format(
                "%d %s bị hỏng khi trả. Đơn mượn: \"%s\".",
                quantity, detail.getEquipment().getName(), borrowRequest.getEventPurpose());

        BorrowerIncident incident = BorrowerIncident.builder()
                .userId(borrowRequest.getRequesterId())
                .borrowRequestId(borrowRequest.getId())
                .borrowRequestDetailId(detail.getId())
                .equipmentId(detail.getEquipment().getId())
                .type(BorrowerIncidentType.DAMAGED)
                .quantity(quantity)
                .description(description)
                .occurredAt(OffsetDateTime.now())
                .createdBy(createdBy)
                .build();

        incidentRepository.save(incident);
        log.info("DAMAGED(qty={}) incident recorded for borrower={}, detail={}",
                quantity, borrowRequest.getRequesterId(), detail.getId());
    }

    @Override
    @Transactional
    public void recordLostFromQuantity(BorrowRequest borrowRequest, BorrowRequestDetail detail,
                                        int quantity, UUID createdBy) {
        if (quantity <= 0) return;

        String description = String.format(
                "%d %s bị mất khi trả. Đơn mượn: \"%s\".",
                quantity, detail.getEquipment().getName(), borrowRequest.getEventPurpose());

        BorrowerIncident incident = BorrowerIncident.builder()
                .userId(borrowRequest.getRequesterId())
                .borrowRequestId(borrowRequest.getId())
                .borrowRequestDetailId(detail.getId())
                .equipmentId(detail.getEquipment().getId())
                .type(BorrowerIncidentType.LOST)
                .quantity(quantity)
                .description(description)
                .occurredAt(OffsetDateTime.now())
                .createdBy(createdBy)
                .build();

        incidentRepository.save(incident);
        log.info("LOST(qty={}) incident recorded for borrower={}, detail={}",
                quantity, borrowRequest.getRequesterId(), detail.getId());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Admin truy vấn
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public Page<BorrowerIncidentResponse> getIncidentsByUser(UUID userId, BorrowerIncidentType type,
                                                              Pageable pageable) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User not found: " + userId);
        }

        Page<BorrowerIncident> page = incidentRepository.findByUserIdAndOptionalType(userId, type, pageable);
        return page.map(incident -> enrich(incident, buildEnrichmentCache(page.getContent())));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BorrowerIncidentResponse> getAllIncidents(BorrowerIncidentType type, String keyword,
                                                           Pageable pageable) {
        String normalizedKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        Page<BorrowerIncident> page = incidentRepository.findAllByOptionalTypeAndKeyword(
                type, normalizedKeyword, pageable);
        EnrichmentCache cache = buildEnrichmentCache(page.getContent());
        return page.map(incident -> enrich(incident, cache));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<BorrowerIncidentSummaryResponse> getBorrowerSummaries(String keyword, Pageable pageable) {
        String normalizedKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        Page<BorrowerIncidentSummaryProjection> page =
                incidentRepository.findBorrowerSummaries(normalizedKeyword, pageable);

        List<UUID> userIds = page.getContent().stream()
                .map(BorrowerIncidentSummaryProjection::getUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<UUID, User> userMap = userIds.isEmpty()
                ? Map.of()
                : userRepository.findAllById(userIds).stream()
                        .collect(Collectors.toMap(User::getId, u -> u));

        return page.map(row -> {
            User user = userMap.get(row.getUserId());
            return BorrowerIncidentSummaryResponse.builder()
                    .userId(row.getUserId())
                    .borrowerEmail(user != null ? user.getEmail() : null)
                    .incidentCount(row.getIncidentCount())
                    .equipmentCount(row.getEquipmentCount())
                    .lastOccurredAt(row.getLastOccurredAt())
                    .build();
        });
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Private helpers
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Builds lookup maps for enrichment to avoid N+1 queries when mapping a page.
     */
    private EnrichmentCache buildEnrichmentCache(List<BorrowerIncident> incidents) {
        List<UUID> userIds = incidents.stream()
                .map(BorrowerIncident::getUserId)
                .filter(Objects::nonNull)
                .distinct().toList();

        List<UUID> requestIds = incidents.stream()
                .map(BorrowerIncident::getBorrowRequestId)
                .filter(Objects::nonNull)
                .distinct().toList();

        List<UUID> equipmentIds = incidents.stream()
                .map(BorrowerIncident::getEquipmentId)
                .filter(Objects::nonNull)
                .distinct().toList();

        List<UUID> skuIds = incidents.stream()
                .map(BorrowerIncident::getSkuId)
                .filter(Objects::nonNull)
                .distinct().toList();

        Map<UUID, User> userMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, u -> u));

        Map<UUID, BorrowRequest> requestMap = requestIds.isEmpty()
                ? Map.of()
                : borrowRequestRepository.findAllById(requestIds).stream()
                        .collect(Collectors.toMap(BorrowRequest::getId, r -> r));

        Map<UUID, Equipment> equipmentMap = equipmentIds.isEmpty()
                ? Map.of()
                : equipmentRepository.findAllById(equipmentIds).stream()
                        .collect(Collectors.toMap(Equipment::getId, e -> e));

        Map<UUID, EquipmentSku> skuMap = skuIds.isEmpty()
                ? Map.of()
                : skuRepository.findAllById(skuIds).stream()
                        .collect(Collectors.toMap(EquipmentSku::getId, s -> s));

        return new EnrichmentCache(userMap, requestMap, equipmentMap, skuMap);
    }

    private BorrowerIncidentResponse enrich(BorrowerIncident incident, EnrichmentCache cache) {
        User user = cache.users().get(incident.getUserId());
        BorrowRequest request = incident.getBorrowRequestId() != null
                ? cache.requests().get(incident.getBorrowRequestId())
                : null;
        Equipment equipment = incident.getEquipmentId() != null
                ? cache.equipment().get(incident.getEquipmentId())
                : null;
        EquipmentSku sku = incident.getSkuId() != null
                ? cache.skus().get(incident.getSkuId())
                : null;

        return BorrowerIncidentResponse.builder()
                .id(incident.getId())
                .userId(incident.getUserId())
                .borrowerEmail(user != null ? user.getEmail() : null)
                .borrowRequestId(incident.getBorrowRequestId())
                .eventPurpose(request != null ? request.getEventPurpose() : null)
                .borrowRequestDetailId(incident.getBorrowRequestDetailId())
                .equipmentId(incident.getEquipmentId())
                .equipmentName(equipment != null ? equipment.getName() : null)
                .skuId(incident.getSkuId())
                .skuCode(sku != null ? sku.getSkuCode() : null)
                .type(incident.getType())
                .quantity(incident.getQuantity())
                .description(incident.getDescription())
                .occurredAt(incident.getOccurredAt())
                .createdBy(incident.getCreatedBy())
                .createdAt(incident.getCreatedAt())
                .build();
    }

    private record EnrichmentCache(
            Map<UUID, User> users,
            Map<UUID, BorrowRequest> requests,
            Map<UUID, Equipment> equipment,
            Map<UUID, EquipmentSku> skus) {
    }
}
