package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.utils.BorrowTimeWindowUtil;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowConfirmDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowDisapproveDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.ResolveConflictRequest;
import com.capstone.campus_facility_management.dto.response.borrow.ConflictGroupResponse;
import com.capstone.campus_facility_management.dto.response.borrow.ConflictSummaryResponse;
import com.capstone.campus_facility_management.entity.BorrowExtensionRequest;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.BorrowScheduleConflict;
import com.capstone.campus_facility_management.entity.BorrowScheduleConflict.ConflictStatus;
import com.capstone.campus_facility_management.entity.BorrowScheduleConflictParticipant;
import com.capstone.campus_facility_management.entity.BorrowScheduleConflictParticipant.ParticipantType;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.BorrowScheduleConflictRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.BorrowAdminService;
import com.capstone.campus_facility_management.service.BorrowConflictService;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.service.BorrowExtensionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowConflictServiceImpl implements BorrowConflictService {

    private final BorrowRequestDetailRepository detailRepository;
    private final UserRepository userRepository;
    private final EquipmentRepository equipmentRepository;
    private final BorrowAdminService borrowAdminService;
    private final BorrowScheduleConflictRepository scheduleConflictRepository;
    private final BorrowExtensionService borrowExtensionService;
    private final BorrowInventoryHelper inventoryHelper;
    private final BorrowTimingProperties borrowTiming;

    // ─────────────────────────────────────────────────────────────────────────
    // Public API
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public List<ConflictGroupResponse> getConflictGroups() {
        List<BorrowRequestDetail> pendingLines =
                detailRepository.findAllUndecidedByRequestStatus(BorrowStatus.PENDING);

        if (pendingLines.isEmpty()) {
            return List.of();
        }

        // Batch-load users by requesterId to avoid N+1
        Set<UUID> requesterIds = pendingLines.stream()
                .map(d -> d.getBorrowRequest().getRequesterId())
                .collect(Collectors.toSet());
        Map<UUID, User> userMap = userRepository.findAllById(requesterIds).stream()
                .collect(Collectors.toMap(User::getId, u -> u));

        // Group lines by equipment
        Map<UUID, List<BorrowRequestDetail>> byEquipment = pendingLines.stream()
                .collect(Collectors.groupingBy(d -> d.getEquipment().getId()));

        List<ConflictGroupResponse> groups = new ArrayList<>();
        for (List<BorrowRequestDetail> equipmentLines : byEquipment.values()) {
            groups.addAll(detectConflictClusters(equipmentLines, userMap));
        }

        // Sort by earliest overlap window start
        groups.sort(Comparator.comparing(g -> g.getOverlapWindow().getStart()));

        // Append persisted extension conflicts (EXTENSION_VS_BORROW).
        groups.addAll(buildExtensionConflictGroups());
        return groups;
    }

    /** Ánh xạ các xung đột gia hạn đang mở sang cùng cấu trúc ConflictGroupResponse. */
    private List<ConflictGroupResponse> buildExtensionConflictGroups() {
        List<BorrowScheduleConflict> open =
                scheduleConflictRepository.findByStatusOrderByOverlapStart(ConflictStatus.OPEN);
        if (open.isEmpty()) {
            return List.of();
        }
        List<ConflictGroupResponse> result = new ArrayList<>();
        for (BorrowScheduleConflict conflict : open) {
            BorrowExtensionRequest extension = conflict.getExtension();
            Equipment equipment = conflict.getEquipment();

            List<ConflictGroupResponse.ConflictLineResponse> lines = new ArrayList<>();
            ConflictGroupResponse.ExtensionInfo extensionInfo = null;

            for (BorrowScheduleConflictParticipant p : conflict.getParticipants()) {
                if (p.getParticipantType() == ParticipantType.EXTENSION) {
                    BorrowRequest borrow = extension.getBorrowRequest();
                    User requester = borrow != null
                            ? userRepository.findById(borrow.getRequesterId()).orElse(null) : null;
                    extensionInfo = ConflictGroupResponse.ExtensionInfo.builder()
                            .extensionId(extension.getId())
                            .borrowRequestId(p.getBorrowRequestId())
                            .requesterName(requester != null ? requester.getFullName() : null)
                            .requesterEmail(requester != null ? requester.getEmail() : null)
                            .eventPurpose(borrow != null ? borrow.getEventPurpose() : null)
                            .originalReturnDate(extension.getOriginalReturnDate())
                            .newReturnDate(extension.getNewReturnDate())
                            .reason(extension.getReason())
                            .requestedQuantity(p.getRequestedQuantity())
                            .build();
                } else {
                    BorrowRequestDetail detail = detailRepository.findById(p.getDetailId()).orElse(null);
                    if (detail == null) {
                        continue;
                    }
                    BorrowRequest req = detail.getBorrowRequest();
                    User user = userRepository.findById(req.getRequesterId()).orElse(null);
                    lines.add(ConflictGroupResponse.ConflictLineResponse.builder()
                            .requestId(req.getId())
                            .detailId(detail.getId())
                            .requesterName(user != null ? user.getFullName() : null)
                            .requesterEmail(user != null ? user.getEmail() : null)
                            .eventPurpose(req.getEventPurpose())
                            .eventLocation(req.getEventLocation())
                            .expectedBorrowDate(req.getExpectedBorrowDate())
                            .expectedReturnDate(req.getExpectedReturnDate())
                            .requestedQuantity(detail.getRequestedQuantity())
                            .createdAt(req.getCreatedAt())
                            .build());
                }
            }

            int capacity = inventoryHelper.usableCapacity(equipment);
            int effectiveSupply = Math.max(0, conflict.getEffectiveSupply());
            int committed = Math.max(0, capacity - effectiveSupply);

            result.add(ConflictGroupResponse.builder()
                    .conflictGroupKey("EXT::" + conflict.getId())
                    .conflictType("EXTENSION_VS_BORROW")
                    .conflictId(conflict.getId())
                    .extensionRequest(extensionInfo)
                    .equipmentId(equipment.getId())
                    .equipmentName(equipment.getName())
                    .managementType(equipment.getManagementType())
                    .effectiveSupply(effectiveSupply)
                    .totalQuantity(capacity)
                    .availableQuantity(effectiveSupply)
                    .committedQuantity(committed)
                    .totalDemand(conflict.getTotalDemand())
                    .shortage(conflict.getShortage())
                    .overlapWindow(ConflictGroupResponse.OverlapWindow.builder()
                            .start(conflict.getOverlapStart())
                            .end(conflict.getOverlapEnd())
                            .build())
                    .lines(lines)
                    .build());
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public ConflictSummaryResponse getSummary() {
        List<ConflictGroupResponse> groups = getConflictGroups();
        int undecidedLines = groups.stream()
                .mapToInt(g -> g.getLines() != null ? g.getLines().size() : 0)
                .sum();
        return ConflictSummaryResponse.builder()
                .openConflictGroups(groups.size())
                .undecidedConflictLines(undecidedLines)
                .build();
    }

    @Override
    @Transactional
    public void resolveConflict(ResolveConflictRequest request, UUID adminId) {
        List<UUID> approveIds = request.getApproveDetailIds() != null
                ? request.getApproveDetailIds() : List.of();
        List<UUID> disapproveIds = request.getDisapproveDetailIds() != null
                ? request.getDisapproveDetailIds() : List.of();

        // Validate no overlap between approve and disapprove lists
        Set<UUID> approveSet = new HashSet<>(approveIds);
        boolean duplicateFound = disapproveIds.stream().anyMatch(approveSet::contains);
        if (duplicateFound) {
            throw new BadRequestException(
                    "Một dòng không thể vừa được duyệt vừa bị từ chối.");
        }

        // Extension conflict branch (EXTENSION_VS_BORROW).
        if (request.getConflictId() != null) {
            resolveExtensionConflict(request, adminId, approveIds, disapproveIds);
            return;
        }

        if (approveIds.isEmpty() && disapproveIds.isEmpty()) {
            throw new BadRequestException("Phải chọn ít nhất một dòng để duyệt hoặc từ chối.");
        }

        BorrowDisapproveDetailRequest disapprovePayload = new BorrowDisapproveDetailRequest();
        disapprovePayload.setNote(request.getRejectNote().trim());

        BorrowConfirmDetailRequest confirmPayload = null;
        if (!approveIds.isEmpty()) {
            confirmPayload = requireConfirmPayload(request);
            validateApproveQuantities(approveIds, disapproveIds);
        }

        int approved = 0;
        int disapproved = 0;

        // Từ chối đơn thua trước để chúng không còn chiếm slot khi confirm đơn thắng.
        for (UUID detailId : disapproveIds) {
            BorrowRequestDetail detail = findUndecidedDetail(detailId);
            borrowAdminService.disapproveBorrowDetail(
                    detail.getBorrowRequest().getId(), detailId, disapprovePayload);
            disapproved++;
        }
        if (!disapproveIds.isEmpty()) {
            detailRepository.flush();
        }

        for (UUID detailId : approveIds) {
            BorrowRequestDetail detail = findUndecidedDetail(detailId);
            borrowAdminService.confirmBorrowDetail(
                    detail.getBorrowRequest().getId(), detailId, confirmPayload);
            approved++;
        }

        log.info("Conflict resolved: approved={}, disapproved={}", approved, disapproved);
    }

    /**
     * Giải quyết xung đột gia hạn: admin duyệt/từ chối gia hạn, đồng thời duyệt/từ chối
     * các dòng PENDING tranh chấp. Ghi lý do quyết định vào audit.
     */
    private void resolveExtensionConflict(ResolveConflictRequest request, UUID adminId,
                                          List<UUID> approveIds, List<UUID> disapproveIds) {
        BorrowScheduleConflict conflict = scheduleConflictRepository.findById(request.getConflictId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Extension conflict not found: " + request.getConflictId()));
        if (conflict.getStatus() != ConflictStatus.OPEN) {
            throw new BadRequestException("Xung đột này đã được giải quyết.");
        }
        boolean approveExtension = Boolean.TRUE.equals(request.getApproveExtension());
        String note = request.getRejectNote().trim();

        BorrowDisapproveDetailRequest disapprovePayload = new BorrowDisapproveDetailRequest();
        disapprovePayload.setNote(note);

        BorrowConfirmDetailRequest confirmPayload = approveIds.isEmpty()
                ? null
                : requireConfirmPayload(request);

        // Approve winning PENDING lines (only meaningful when rejecting the extension).
        for (UUID detailId : approveIds) {
            BorrowRequestDetail detail = findUndecidedDetail(detailId);
            borrowAdminService.confirmBorrowDetail(
                    detail.getBorrowRequest().getId(), detailId, confirmPayload);
        }
        // Disapprove losing PENDING lines.
        for (UUID detailId : disapproveIds) {
            BorrowRequestDetail detail = findUndecidedDetail(detailId);
            borrowAdminService.disapproveBorrowDetail(detail.getBorrowRequest().getId(), detailId, disapprovePayload);
        }

        UUID extensionId = conflict.getExtension().getId();
        if (approveExtension) {
            borrowExtensionService.applyExtensionApproval(extensionId, adminId, note);
        } else {
            borrowExtensionService.applyExtensionRejection(extensionId, adminId, note);
        }
        log.info("Extension conflict {} resolved by admin {}: approveExtension={}, approvedLines={}, disapprovedLines={}",
                conflict.getId(), adminId, approveExtension, approveIds.size(), disapproveIds.size());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Private helpers
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Tìm tất cả các cluster xung đột trong tập dòng của một thiết bị.
     * Cluster = tập dòng liên thông qua quan hệ "trùng thời gian" (BFS).
     * Conflict detection dùng slot capacity only — không dùng kho vật lý.
     */
    private List<ConflictGroupResponse> detectConflictClusters(
            List<BorrowRequestDetail> lines,
            Map<UUID, User> userMap) {

        Equipment equipment = equipmentRepository.findById(lines.get(0).getEquipment().getId())
                .orElse(lines.get(0).getEquipment());
        List<ConflictGroupResponse> result = new ArrayList<>();
        Set<UUID> visited = new HashSet<>();

        for (BorrowRequestDetail seed : lines) {
            if (visited.contains(seed.getId())) continue;

            List<BorrowRequestDetail> cluster = buildCluster(seed, lines);
            cluster.forEach(d -> visited.add(d.getId()));

            // Compute overlap window of this cluster
            OffsetDateTime windowStart = cluster.stream()
                    .map(d -> d.getBorrowRequest().getExpectedBorrowDate())
                    .min(Comparator.naturalOrder()).orElseThrow();
            OffsetDateTime windowEnd = cluster.stream()
                    .map(d -> d.getBorrowRequest().getExpectedReturnDate())
                    .max(Comparator.naturalOrder()).orElseThrow();

            // Only clusters > 1 line can be conflicts
            if (cluster.size() < 2) continue;

            int totalDemand = cluster.stream()
                    .mapToInt(BorrowRequestDetail::getRequestedQuantity)
                    .sum();
            int committed = detailRepository.sumCommittedQuantityOverlapping(
                    equipment.getId(),
                    BorrowTimeWindowUtil.truncateToMinute(windowStart),
                    BorrowTimeWindowUtil.truncateToMinute(windowEnd),
                    borrowTiming.turnoverBufferMinutes());
            // Slot supply: usable capacity (excludes DAMAGED/LOST) − committed overlapping
            int capacity = inventoryHelper.usableCapacity(equipment);
            int effectiveSupply = Math.max(0, capacity - committed);

            if (totalDemand <= effectiveSupply) continue; // enough slot capacity — not a conflict

            int shortage = totalDemand - effectiveSupply;
            String key = equipment.getId() + "::" + windowStart + "::" + windowEnd;

            List<ConflictGroupResponse.ConflictLineResponse> lineResponses = cluster.stream()
                    .map(d -> buildLineResponse(d, userMap))
                    .sorted(Comparator.comparing(ConflictGroupResponse.ConflictLineResponse::getCreatedAt))
                    .toList();

            result.add(ConflictGroupResponse.builder()
                    .conflictGroupKey(key)
                    .equipmentId(equipment.getId())
                    .equipmentName(equipment.getName())
                    .managementType(equipment.getManagementType())
                    .effectiveSupply(effectiveSupply)
                    .totalQuantity(capacity)
                    .availableQuantity(effectiveSupply)
                    .committedQuantity(committed)
                    .totalDemand(totalDemand)
                    .shortage(shortage)
                    .overlapWindow(ConflictGroupResponse.OverlapWindow.builder()
                            .start(windowStart)
                            .end(windowEnd)
                            .build())
                    .lines(lineResponses)
                    .build());
        }

        return result;
    }

    /**
     * BFS: tìm tất cả dòng trong tập {@code all} có thời gian trùng với {@code seed}
     * hoặc trùng với bất kỳ dòng nào đã tìm thấy (liên thông bắc cầu).
     */
    private List<BorrowRequestDetail> buildCluster(
            BorrowRequestDetail seed,
            List<BorrowRequestDetail> all) {

        List<BorrowRequestDetail> cluster = new ArrayList<>();
        Queue<BorrowRequestDetail> queue = new LinkedList<>();
        Set<UUID> inCluster = new HashSet<>();

        queue.add(seed);
        inCluster.add(seed.getId());

        while (!queue.isEmpty()) {
            BorrowRequestDetail current = queue.poll();
            cluster.add(current);
            BorrowRequest req = current.getBorrowRequest();

            for (BorrowRequestDetail other : all) {
                if (inCluster.contains(other.getId())) continue;
                BorrowRequest otherReq = other.getBorrowRequest();
                if (BorrowTimeWindowUtil.overlapsByMinute(
                        req.getExpectedBorrowDate(), req.getExpectedReturnDate(),
                        otherReq.getExpectedBorrowDate(), otherReq.getExpectedReturnDate(),
                        borrowTiming.getTurnover().getBufferTime())) {
                    queue.add(other);
                    inCluster.add(other.getId());
                }
            }
        }

        return cluster;
    }

    private ConflictGroupResponse.ConflictLineResponse buildLineResponse(
            BorrowRequestDetail detail, Map<UUID, User> userMap) {

        BorrowRequest req = detail.getBorrowRequest();
        User user = userMap.get(req.getRequesterId());
        return ConflictGroupResponse.ConflictLineResponse.builder()
                .requestId(req.getId())
                .detailId(detail.getId())
                .requesterName(user != null ? user.getFullName() : null)
                .requesterEmail(user != null ? user.getEmail() : null)
                .eventPurpose(req.getEventPurpose())
                .eventLocation(req.getEventLocation())
                .expectedBorrowDate(req.getExpectedBorrowDate())
                .expectedReturnDate(req.getExpectedReturnDate())
                .requestedQuantity(detail.getRequestedQuantity())
                .createdAt(req.getCreatedAt())
                .build();
    }

    private BorrowConfirmDetailRequest requireConfirmPayload(ResolveConflictRequest request) {
        String pickup = request.getPickupLocation() != null ? request.getPickupLocation().trim() : "";
        if (pickup.isEmpty()) {
            throw new BadRequestException(
                    "Vui lòng nhập nơi lấy thiết bị khi duyệt dòng trong xung đột.");
        }
        if (pickup.length() > 200) {
            throw new BadRequestException("Nơi lấy thiết bị tối đa 200 ký tự.");
        }
        BorrowConfirmDetailRequest payload = new BorrowConfirmDetailRequest();
        payload.setPickupLocation(pickup);
        return payload;
    }

    private BorrowRequestDetail findUndecidedDetail(UUID detailId) {
        BorrowRequestDetail detail = detailRepository.findById(detailId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment line not found: " + detailId));

        if (detail.getBorrowRequest().getStatus() != BorrowStatus.PENDING) {
            throw new BadRequestException(
                    "Dòng " + detailId + " không thuộc đơn PENDING.");
        }
        if (detail.isConfirmedByAdmin() || detail.isDisapprovedByAdmin()) {
            throw new BadRequestException(
                    "Dòng " + detailId + " đã có quyết định trước đó.");
        }
        return detail;
    }

    /**
     * Tổng SL các dòng duyệt không được vượt remaining-in-window (time-slot).
     * Gom theo (equipmentId, borrowDate, returnDate).
     * Các dòng sắp bị từ chối trong cùng thao tác không chiếm slot.
     */
    private void validateApproveQuantities(List<UUID> approveDetailIds, List<UUID> disapproveDetailIds) {
        record WindowKey(UUID equipmentId, OffsetDateTime borrowDate, OffsetDateTime returnDate) {}

        Map<WindowKey, List<BorrowRequestDetail>> groups = new HashMap<>();
        Map<UUID, String> equipmentNames = new HashMap<>();
        List<UUID> loserIds = disapproveDetailIds != null ? disapproveDetailIds : List.of();

        for (UUID detailId : approveDetailIds) {
            BorrowRequestDetail detail = findUndecidedDetail(detailId);
            BorrowRequest req = detail.getBorrowRequest();
            Equipment equipment = equipmentRepository.findById(detail.getEquipment().getId())
                    .orElse(detail.getEquipment());
            WindowKey key = new WindowKey(
                    equipment.getId(),
                    BorrowTimeWindowUtil.truncateToMinute(req.getExpectedBorrowDate()),
                    BorrowTimeWindowUtil.truncateToMinute(req.getExpectedReturnDate()));
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(detail);
            equipmentNames.putIfAbsent(equipment.getId(), equipment.getName());
        }

        for (Map.Entry<WindowKey, List<BorrowRequestDetail>> entry : groups.entrySet()) {
            WindowKey key = entry.getKey();
            List<BorrowRequestDetail> group = entry.getValue();
            int groupQty = group.stream().mapToInt(BorrowRequestDetail::getRequestedQuantity).sum();

            // overlapping includes this group's PENDING demand; subtract it to get outside demand
            int overlapping = detailRepository.sumOverlappingDemand(
                    key.equipmentId(), key.borrowDate(), key.returnDate(), null,
                    borrowTiming.turnoverBufferMinutes());
            int loserQty = 0;
            for (UUID disapproveId : loserIds) {
                BorrowRequestDetail loser = findUndecidedDetail(disapproveId);
                if (!loser.getEquipment().getId().equals(key.equipmentId())) {
                    continue;
                }
                BorrowRequest loserReq = loser.getBorrowRequest();
                if (BorrowTimeWindowUtil.overlapsByMinute(
                        key.borrowDate(), key.returnDate(),
                        loserReq.getExpectedBorrowDate(), loserReq.getExpectedReturnDate(),
                        borrowTiming.getTurnover().getBufferTime())) {
                    loserQty += loser.getRequestedQuantity();
                }
            }
            int outsideDemand = Math.max(0, overlapping - groupQty - loserQty);
            Equipment equipment = equipmentRepository.findById(key.equipmentId()).orElseThrow();
            int remaining = Math.max(0, inventoryHelper.usableCapacity(equipment) - outsideDemand);

            if (groupQty > remaining) {
                throw new ConflictException(
                        "Tổng số lượng duyệt (" + groupQty + ") vượt quá slot khả dụng ("
                                + remaining + ") trong khung giờ cho: "
                                + equipmentNames.get(key.equipmentId())
                                + ". Vui lòng bỏ bớt dòng hoặc từ chối đơn không đủ slot.");
            }
        }
    }
}
