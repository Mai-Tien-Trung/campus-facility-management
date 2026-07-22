package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.*;
import com.capstone.campus_facility_management.dto.request.CreateAuditRequest;
import com.capstone.campus_facility_management.dto.request.CreateAuditSessionRequest;
import com.capstone.campus_facility_management.dto.request.ScanSkuRequest;
import com.capstone.campus_facility_management.dto.request.UpdateItemQuantityRequest;
import com.capstone.campus_facility_management.dto.response.AuditSessionDetailResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionItemResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionResponse;
import com.capstone.campus_facility_management.entity.*;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.*;
import com.capstone.campus_facility_management.repository.projection.SessionStatsProjection;
import com.capstone.campus_facility_management.service.AuditSessionService;
import com.capstone.campus_facility_management.service.EquipmentAuditService;
import com.capstone.campus_facility_management.service.EquipmentSkuLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditSessionServiceImpl implements AuditSessionService {

    private final AuditSessionRepository sessionRepository;
    private final AuditSessionItemRepository itemRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentSkuRepository skuRepository;
    private final ImportBatchRepository importBatchRepository;
    private final EquipmentAuditRepository auditRepository;
    private final UserRepository userRepository;
    private final EquipmentSkuLogService skuLogService;
    private final EquipmentAuditService equipmentAuditService;

    // ────────────────────────────────────────────────────────────────────────
    // A1 — Tạo phiếu + Pre-populate items
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public AuditSessionResponse createSession(CreateAuditSessionRequest request) {
        if (request.getBatchId() != null && request.getScope() == AuditScope.BY_SERIAL) {
            throw new BadRequestException("batchId chỉ áp dụng cho phiếu kiểm kê BY_QUANTITY.");
        }

        UUID createdBy = getCurrentUserId();

        // 1. Tạo phiếu
        AuditSession session = AuditSession.builder()
                .name(request.getName())
                .notes(request.getNotes())
                .scope(request.getScope())
                .createdBy(createdBy)
                .build();
        session = sessionRepository.save(session);

        // 2. Query equipment theo scope
        List<Equipment> equipments = queryEquipmentByScope(request);

        // Guard: không có thiết bị nào phù hợp scope
        if (equipments.isEmpty()) {
            throw new BadRequestException(
                    "Không có thiết bị nào trong kho phù hợp với scope: " + request.getScope());
        }

        // 3. Pre-populate items
        List<AuditSessionItem> items = new ArrayList<>();
        for (Equipment equipment : equipments) {
            if (equipment.getManagementType() == ManagementType.BY_QUANTITY) {
                items.addAll(buildByQuantityItems(session.getId(), equipment, request.getBatchId()));
            } else {
                items.addAll(buildBySerialItems(session.getId(), equipment));
            }
        }
        if (items.isEmpty()) {
            throw new BadRequestException(
                    "Không có tồn kho cần kiểm trong scope: " + request.getScope());
        }
        itemRepository.saveAll(items);

        log.info("Tạo phiếu kiểm kê: sessionId={}, scope={}, totalItems={}",
                session.getId(), request.getScope(), items.size());

        return toSessionResponse(session);
    }

    // ────────────────────────────────────────────────────────────────────────
    // A2 — Danh sách phiếu kiểm kê
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public Page<AuditSessionResponse> getAllSessions(Pageable pageable) {
        // Strip sort — ordering cố định trong @Query
        PageRequest unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return sessionRepository.findAllOrderByCreatedAtDesc(unsorted)
                .map(this::toSessionResponse);
    }

    // ────────────────────────────────────────────────────────────────────────
    // A3 — Chi tiết phiếu
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public AuditSessionDetailResponse getSessionDetail(UUID sessionId) {
        AuditSession session = getSessionOrThrow(sessionId);
        List<AuditSessionItem> allItems = itemRepository.findAllBySessionId(sessionId);

        // Fix 4: Build nameCache trước — 1 query lấy tên tất cả equipment,
        // thay vì query DB mỗi item trong vòng lặp (N queries).
        Set<UUID> equipmentIds = allItems.stream()
                .map(AuditSessionItem::getEquipmentId)
                .collect(Collectors.toSet());
        Map<UUID, String> nameCache = equipmentRepository.findAllById(equipmentIds).stream()
                .collect(Collectors.toMap(Equipment::getId, Equipment::getName));

        Set<UUID> batchIds = allItems.stream()
                .map(AuditSessionItem::getBatchId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> batchCodeCache = importBatchRepository.findAllById(batchIds).stream()
                .collect(Collectors.toMap(ImportBatch::getId, ImportBatch::getBatchCode));

        // Phân nhóm: BY_SERIAL (skuId != null) | BY_QUANTITY (skuId == null)
        Map<Boolean, List<AuditSessionItem>> grouped = allItems.stream()
                .collect(Collectors.partitioningBy(i -> i.getSkuId() != null));

        List<AuditSessionItemResponse> bySerialItems = grouped.get(true).stream()
                .map(i -> toItemResponse(i, false, nameCache, batchCodeCache))
                .toList();

        List<AuditSessionItemResponse> byQuantityItems = grouped.get(false).stream()
                .map(i -> toItemResponse(i, false, nameCache, batchCodeCache))
                .toList();

        return AuditSessionDetailResponse.builder()
                .session(toSessionResponse(session))
                .bySerialItems(bySerialItems)
                .byQuantityItems(byQuantityItems)
                .build();
    }

    // ────────────────────────────────────────────────────────────────────────
    // A4 — Quét barcode SKU
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public AuditSessionItemResponse scanSku(UUID sessionId, ScanSkuRequest request) {
        AuditSession session = getSessionOrThrow(sessionId);
        assertInProgress(session);

        AuditSessionItem item = itemRepository
                .findBySessionIdAndSkuCode(sessionId, request.getSkuCode())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "SKU '" + request.getSkuCode() + "' không thuộc phiếu kiểm kê này."));

        // SKU đang BORROWED/RESERVED — hệ thống đã auto-confirm, không cần quét
        if (item.isAutoConfirmed()) {
            log.info("Scan SKU {} — isAutoConfirmed, bỏ qua", request.getSkuCode());
            return toItemResponse(item, true); // alreadyConfirmed = true
        }

        item.setIsFound(true);
        itemRepository.save(item);

        log.info("Scan SKU {} — is_found = true", request.getSkuCode());
        return toItemResponse(item, false);
    }

    // ────────────────────────────────────────────────────────────────────────
    // A5 — Cập nhật số lượng BY_QUANTITY
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public AuditSessionItemResponse updateItemQuantity(UUID sessionId, UUID itemId,
                                                       UpdateItemQuantityRequest request) {
        AuditSession session = getSessionOrThrow(sessionId);
        assertInProgress(session);

        AuditSessionItem item = itemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Item không tồn tại: " + itemId));

        if (!item.getSessionId().equals(sessionId)) {
            throw new BadRequestException("Item không thuộc phiếu kiểm kê này.");
        }
        if (item.getSkuId() != null) {
            throw new BadRequestException("Item này là BY_SERIAL — dùng API scan để cập nhật.");
        }

        // null = xóa số đã nhập (bỏ qua khi complete)
        item.setCountedQuantity(request.getCountedQuantity());
        itemRepository.save(item);

        log.info("Update quantity: itemId={}, countedQuantity={}", itemId, request.getCountedQuantity());
        return toItemResponse(item, false);
    }

    // ────────────────────────────────────────────────────────────────────────
    // A6 — Complete phiếu → cập nhật kho
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public AuditSessionResponse completeSession(UUID sessionId) {
        AuditSession session = getSessionOrThrow(sessionId);
        assertInProgress(session);

        UUID adminId = getCurrentUserId();

        // ── BY_QUANTITY ──────────────────────────────────────────────────────
        List<AuditSessionItem> byQuantityItems = itemRepository.findByQuantityItemsWithCount(sessionId);
        handleByQuantityComplete(session, byQuantityItems, adminId);

        // ── BY_SERIAL ────────────────────────────────────────────────────────
        List<UUID> serialEquipmentIds = itemRepository.findDistinctEquipmentIdsBySerialInSession(sessionId);
        for (UUID equipmentId : serialEquipmentIds) {
            handleBySerialComplete(sessionId, equipmentId, session.getName(), adminId);
        }

        // Đóng phiếu
        session.setStatus(AuditSessionStatus.COMPLETED);
        session.setCompletedAt(OffsetDateTime.now());
        sessionRepository.save(session);

        log.info("Phiếu kiểm kê hoàn thành: sessionId={}", sessionId);
        return toSessionResponse(session);
    }

    // ────────────────────────────────────────────────────────────────────────
    // Private helpers
    // ────────────────────────────────────────────────────────────────────────

    /**
     * Hoàn tất các item BY_QUANTITY.
     *
     * <p>Phase 1 chuyển BY_QUANTITY sang 1 item / batch. Vì vậy không được dùng
     * countedQuantity của từng item để set thẳng totalQuantity của equipment.
     * Thay vào đó cập nhật usable/lost ở batch rồi aggregate delta theo equipment.</p>
     */
    private void handleByQuantityComplete(
            AuditSession session,
            List<AuditSessionItem> byQuantityItems,
            UUID adminId
    ) {
        if (byQuantityItems.isEmpty()) return;

        Map<UUID, Integer> equipmentDeltas = new HashMap<>();
        List<AuditSessionItem> legacyItems = new ArrayList<>();

        for (AuditSessionItem item : byQuantityItems) {
            if (item.getCountedQuantity() == null) continue;

            if (item.getBatchId() == null) {
                legacyItems.add(item);
                continue;
            }

            ImportBatch batch = importBatchRepository.findByIdWithLock(item.getBatchId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Không tìm thấy lô nhập: " + item.getBatchId()));

            int counted = item.getCountedQuantity();
            if (counted > batch.getQuantity()) {
                throw new BadRequestException(
                        "Số lượng đếm được của lô " + batch.getBatchCode()
                                + " không được vượt quá số lượng nhập ban đầu.");
            }

            int systemQuantity = item.getSystemQuantity() != null
                    ? item.getSystemQuantity()
                    : batch.getUsableQuantity();
            int delta = counted - systemQuantity;
            if (delta == 0) continue;

            batch.setUsableQuantity(counted);
            if (delta < 0) {
                batch.setLostQuantity(batch.getLostQuantity() + Math.abs(delta));
            } else {
                batch.setLostQuantity(Math.max(0, batch.getLostQuantity() - delta));
            }
            importBatchRepository.save(batch);

            equipmentDeltas.merge(item.getEquipmentId(), delta, Integer::sum);
            log.info("BY_QUANTITY batch audit: batch={}, counted={}, system={}, delta={}",
                    batch.getBatchCode(), counted, systemQuantity, delta);
        }

        for (AuditSessionItem legacyItem : legacyItems) {
            CreateAuditRequest auditRequest = new CreateAuditRequest();
            auditRequest.setEquipmentId(legacyItem.getEquipmentId());
            auditRequest.setNewQty(legacyItem.getCountedQuantity());
            auditRequest.setReason("Kiểm kê định kỳ — phiếu: " + session.getName());
            equipmentAuditService.createAudit(auditRequest, session.getId());
            log.info("BY_QUANTITY legacy audit: equipmentId={}, newQty={}",
                    legacyItem.getEquipmentId(), legacyItem.getCountedQuantity());
        }

        for (Map.Entry<UUID, Integer> entry : equipmentDeltas.entrySet()) {
            int totalDelta = entry.getValue();
            if (totalDelta == 0) continue;

            Equipment equipment = equipmentRepository.findByIdWithLock(entry.getKey())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Không tìm thấy thiết bị: " + entry.getKey()));

            int previousQty = equipment.getTotalQuantity();
            int newQty = previousQty + totalDelta;
            int newAvailable = Math.max(0, Math.min(equipment.getAvailableQuantity() + totalDelta, newQty));

            equipment.setTotalQuantity(newQty);
            equipment.setAvailableQuantity(newAvailable);
            equipmentRepository.save(equipment);

            EquipmentAudit audit = EquipmentAudit.builder()
                    .equipment(equipment)
                    .previousQty(previousQty)
                    .newQty(newQty)
                    .reason("Kiểm kê định kỳ theo lô — phiếu: " + session.getName()
                            + " (delta=" + totalDelta + ")")
                    .createdBy(adminId)
                    .sessionId(session.getId())
                    .build();
            auditRepository.save(audit);

            log.info("BY_QUANTITY equipment aggregate audit: equipmentId={}, delta={}, newQty={}",
                    entry.getKey(), totalDelta, newQty);
        }
    }

    /**
     * Xử lý hoàn thành kiểm kê BY_SERIAL cho 1 thiết bị.
     * Khác với kiểm kê đột xuất: cho phép mark LOST cả SKU ở MAINTENANCE/DAMAGED
     * (không chỉ AVAILABLE) vì audit session pre-populate tất cả status != LOST.
     */
    private void handleBySerialComplete(UUID sessionId, UUID equipmentId,
                                        String sessionName, UUID adminId) {
        List<AuditSessionItem> allSerialItems = itemRepository
                .findBySerialItemsBySessionAndEquipment(sessionId, equipmentId);

        // F8: is_found IS NULL cũng coi như mất — chưa quét = không tìm thấy
        List<AuditSessionItem> lostItems = allSerialItems.stream()
                .filter(i -> !i.isAutoConfirmed())
                .filter(i -> i.getIsFound() == null || !i.getIsFound())
                .toList();

        if (lostItems.isEmpty()) return; // tất cả SKU đều tìm thấy

        Equipment equipment = equipmentRepository.findByIdWithLock(equipmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy thiết bị: " + equipmentId));

        int previousQty = equipment.getTotalQuantity();
        int availableDelta = 0;
        // Fix 3: đếm số SKU đã xử lý thực tế, thiếu
        // lỗi nếu dùng lostItems.size() vì vòng lặp có thể skip 1 số item (sku null / đã LOST)
        int actualLostCount = 0;

        for (AuditSessionItem lostItem : lostItems) {
            EquipmentSku sku = skuRepository.findByIdWithActiveEquipment(lostItem.getSkuId())
                    .orElse(null);
            if (sku == null || sku.getStatus() == SkuStatus.LOST) continue;

            actualLostCount++; // chỉ đếm SKU thực sự bị xử lý
            SkuStatus fromStatus = sku.getStatus();

            // Chỉ AVAILABLE → LOST mới giảm available_quantity
            if (fromStatus == SkuStatus.AVAILABLE) {
                availableDelta--;
            }

            sku.setStatus(SkuStatus.LOST);
            skuRepository.save(sku);

            skuLogService.logStatusChange(
                    sku,
                    fromStatus,
                    SkuStatus.LOST,
                    adminId,
                    SkuLogSource.AUDIT_LOST,
                    "Kiểm kê định kỳ — phiếu: " + sessionName
            );

            log.info("SKU {} {} → LOST (audit session)", sku.getSkuCode(), fromStatus);
        }

        if (actualLostCount == 0) return; // tất cả đã là LOST từ trước, không cần tạo audit record

        // Dùng actualLostCount (số SKU thực sự xử lý), không phải lostItems.size()
        int newTotalQty = previousQty - actualLostCount;
        int newAvailableQty = Math.max(0, equipment.getAvailableQuantity() + availableDelta);
        equipment.setTotalQuantity(newTotalQty);
        equipment.setAvailableQuantity(newAvailableQty);
        equipmentRepository.save(equipment);

        // Tạo audit record với sessionId
        EquipmentAudit audit = EquipmentAudit.builder()
                .equipment(equipment)
                .previousQty(previousQty)
                .newQty(newTotalQty)
                .reason("Kiểm kê định kỳ — phiếu: " + sessionName
                        + " (" + actualLostCount + " SKU không tìm thấy)")
                .createdBy(adminId)
                .sessionId(sessionId)
                .build();
        auditRepository.save(audit);

        log.info("BY_SERIAL audit: equipmentId={}, actualLostCount={}, newQty={}",
                equipmentId, actualLostCount, newTotalQty);
    }

    /**
     * Query equipment theo AuditScope — Fix 1: dùng query thẳng trong repository,
     * không load toàn bộ rồi filter trong Java.
     */
    private List<Equipment> queryEquipmentByScope(CreateAuditSessionRequest request) {
        ManagementType managementType = switch (request.getScope()) {
            case ALL -> null;
            case BY_SERIAL -> ManagementType.BY_SERIAL;
            case BY_QUANTITY -> ManagementType.BY_QUANTITY;
        };
        return equipmentRepository.findAuditCandidates(
                managementType,
                request.getCategoryId(),
                request.getEquipmentId());
    }

    /**
     * Tạo AuditSessionItem cho thiết bị BY_QUANTITY.
     * Phase 1: ưu tiên 1 row / lô nhập còn usableQuantity.
     * Fallback legacy: nếu thiết bị có tồn nhưng chưa có batch, vẫn tạo 1 row / equipment.
     */
    private List<AuditSessionItem> buildByQuantityItems(UUID sessionId, Equipment equipment, UUID requestedBatchId) {
        List<ImportBatch> batches;
        if (requestedBatchId != null) {
            batches = importBatchRepository.findById(requestedBatchId)
                    .filter(batch -> batch.getEquipment().getId().equals(equipment.getId()))
                    .filter(batch -> batch.getUsableQuantity() > 0)
                    .map(List::of)
                    .orElse(List.of());
        } else {
            batches = importBatchRepository
                    .findByEquipmentIdAndUsableQuantityGreaterThanOrderByCreatedAtDesc(equipment.getId(), 0);
        }

        if (batches.isEmpty()) {
            if (equipment.getTotalQuantity() <= 0) {
                return List.of();
            }
            return List.of(AuditSessionItem.builder()
                    .sessionId(sessionId)
                    .equipmentId(equipment.getId())
                    .systemQuantity(equipment.getTotalQuantity())
                    .build());
        }

        return batches.stream()
                .map(batch -> AuditSessionItem.builder()
                        .sessionId(sessionId)
                        .equipmentId(equipment.getId())
                        .batchId(batch.getId())
                        .systemQuantity(batch.getUsableQuantity())
                        .build())
                .toList();
    }

    /**
     * Tạo AuditSessionItem cho từng SKU của thiết bị BY_SERIAL (status != LOST).
     * BORROWED/RESERVED → is_found = true, isAutoConfirmed = true.
     * AVAILABLE/MAINTENANCE/DAMAGED → is_found = null, isAutoConfirmed = false.
     */
    private List<AuditSessionItem> buildBySerialItems(UUID sessionId, Equipment equipment) {
        // Fix 1: query thẳng status != LOST, không load toàn bộ rồi filter trong Java
        List<EquipmentSku> skus = skuRepository
                .findByEquipmentIdAndStatusNot(equipment.getId(), SkuStatus.LOST);

        return skus.stream().map(sku -> {
            boolean autoConfirmed = sku.getStatus() == SkuStatus.BORROWED
                    || sku.getStatus() == SkuStatus.RESERVED;
            return AuditSessionItem.builder()
                    .sessionId(sessionId)
                    .equipmentId(equipment.getId())
                    .skuId(sku.getId())
                    .skuCode(sku.getSkuCode())
                    .isFound(autoConfirmed ? true : null)
                    .isAutoConfirmed(autoConfirmed)
                    .build();
        }).toList();
    }

    /**
     * Guard: chỉ cho phép thao tác khi phiếu IN_PROGRESS.
     */
    private void assertInProgress(AuditSession session) {
        if (session.getStatus() == AuditSessionStatus.COMPLETED) {
            throw new ConflictException("Phiếu kiểm kê đã hoàn thành, không thể chỉnh sửa.");
        }
    }

    private AuditSession getSessionOrThrow(UUID sessionId) {
        return sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy phiếu kiểm kê: " + sessionId));
    }

    /**
     * Lấy UUID Admin đang đăng nhập từ SecurityContext.
     */
    private UUID getCurrentUserId() {
        try {
            String email = SecurityContextHolder.getContext().getAuthentication().getName();
            return userRepository.findByEmail(email)
                    .map(User::getId)
                    .orElse(null);
        } catch (Exception e) {
            log.warn("Không thể lấy thông tin người dùng: {}", e.getMessage());
            return null;
        }
    }

    // ────────────────────────────────────────────────────────────────────────
    // Mapping helpers
    // ────────────────────────────────────────────────────────────────────────

    private AuditSessionResponse toSessionResponse(AuditSession session) {
        String createdByName = null;
        if (session.getCreatedBy() != null) {
            createdByName = userRepository.findById(session.getCreatedBy())
                    .map(u -> u.getFullName() != null ? u.getFullName() : u.getEmail())
                    .orElse("Unknown");
        }

        // Fix 3: 1 query duy nhất thay vì 4 COUNT riêng lẻ
        var stats = itemRepository.countStatsBySessionId(session.getId());

        return AuditSessionResponse.builder()
                .id(session.getId())
                .name(session.getName())
                .notes(session.getNotes())
                .scope(session.getScope())
                .status(session.getStatus())
                .createdByName(createdByName)
                .createdAt(session.getCreatedAt())
                .completedAt(session.getCompletedAt())
                .totalItems(stats.getTotalItems())
                .foundItems(stats.getFoundItems())
                .pendingItems(stats.getPendingItems())
                .autoConfirmedItems(stats.getAutoConfirmedItems())
                .build();
    }

    /**
     * Fix 4: Mapping với nameCache — dùng cho A3 (nhiều items, 1 query trước đó).
     */
    private AuditSessionItemResponse toItemResponse(AuditSessionItem item, boolean alreadyConfirmed,
                                                    Map<UUID, String> nameCache,
                                                    Map<UUID, String> batchCodeCache) {
        String equipmentName = nameCache.getOrDefault(item.getEquipmentId(), "Unknown");
        String batchCode = item.getBatchId() != null ? batchCodeCache.get(item.getBatchId()) : null;

        Integer delta = null;
        if (item.getSkuId() == null && item.getCountedQuantity() != null
                && item.getSystemQuantity() != null) {
            delta = item.getCountedQuantity() - item.getSystemQuantity();
        }

        return AuditSessionItemResponse.builder()
                .id(item.getId())
                .equipmentId(item.getEquipmentId())
                .equipmentName(equipmentName)
                .batchId(item.getBatchId())
                .batchCode(batchCode)
                .skuId(item.getSkuId())
                .skuCode(item.getSkuCode())
                .isFound(item.getIsFound())
                .isAutoConfirmed(item.isAutoConfirmed())
                .alreadyConfirmed(alreadyConfirmed)
                .systemQuantity(item.getSystemQuantity())
                .countedQuantity(item.getCountedQuantity())
                .delta(delta)
                .updatedAt(item.getUpdatedAt())
                .build();
    }

    /**
     * Overload — dùng cho A4/A5 khi chỉ có 1 item, tránh truyền cache không cần thiết.
     */
    private AuditSessionItemResponse toItemResponse(AuditSessionItem item, boolean alreadyConfirmed) {
        String equipmentName = equipmentRepository.findById(item.getEquipmentId())
                .map(Equipment::getName).orElse("Unknown");
        Map<UUID, String> batchCodeCache = Map.of();
        if (item.getBatchId() != null) {
            batchCodeCache = importBatchRepository.findById(item.getBatchId())
                    .map(batch -> Map.of(batch.getId(), batch.getBatchCode()))
                    .orElse(Map.of());
        }
        return toItemResponse(
                item,
                alreadyConfirmed,
                Map.of(item.getEquipmentId(), equipmentName),
                batchCodeCache);
    }
}
