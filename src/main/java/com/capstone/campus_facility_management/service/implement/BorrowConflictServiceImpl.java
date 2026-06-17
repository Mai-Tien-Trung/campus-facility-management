package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.utils.BorrowTimeWindowUtil;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowDisapproveDetailRequest;
import com.capstone.campus_facility_management.dto.request.borrow.ResolveConflictRequest;
import com.capstone.campus_facility_management.dto.response.borrow.ConflictGroupResponse;
import com.capstone.campus_facility_management.dto.response.borrow.ConflictSummaryResponse;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.BorrowAdminService;
import com.capstone.campus_facility_management.service.BorrowConflictService;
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
    private final BorrowInventoryHelper inventoryHelper;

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
        return groups;
    }

    @Override
    @Transactional(readOnly = true)
    public ConflictSummaryResponse getSummary() {
        List<ConflictGroupResponse> groups = getConflictGroups();
        int undecidedLines = groups.stream()
                .mapToInt(g -> g.getLines().size())
                .sum();
        return ConflictSummaryResponse.builder()
                .openConflictGroups(groups.size())
                .undecidedConflictLines(undecidedLines)
                .build();
    }

    @Override
    @Transactional
    public void resolveConflict(ResolveConflictRequest request) {
        // Validate no overlap between approve and disapprove lists
        Set<UUID> approveSet = new HashSet<>(request.getApproveDetailIds());
        boolean duplicateFound = request.getDisapproveDetailIds().stream()
                .anyMatch(approveSet::contains);
        if (duplicateFound) {
            throw new BadRequestException(
                    "Một dòng không thể vừa được duyệt vừa bị từ chối.");
        }

        List<UUID> approveIds = request.getApproveDetailIds() != null
                ? request.getApproveDetailIds() : List.of();
        List<UUID> disapproveIds = request.getDisapproveDetailIds() != null
                ? request.getDisapproveDetailIds() : List.of();

        if (approveIds.isEmpty() && disapproveIds.isEmpty()) {
            throw new BadRequestException("Phải chọn ít nhất một dòng để duyệt hoặc từ chối.");
        }

        BorrowDisapproveDetailRequest disapprovePayload = new BorrowDisapproveDetailRequest();
        disapprovePayload.setNote(request.getRejectNote().trim());

        if (!approveIds.isEmpty()) {
            for (UUID detailId : approveIds) {
                BorrowRequestDetail detail = findUndecidedDetail(detailId);
                Equipment equipment = equipmentRepository.findById(detail.getEquipment().getId())
                        .orElse(detail.getEquipment());
                inventoryHelper.reconcileAvailableQuantity(equipment);
            }
            validateApproveQuantities(approveIds);
        }

        int approved = 0;
        int disapproved = 0;

        for (UUID detailId : approveIds) {
            BorrowRequestDetail detail = findUndecidedDetail(detailId);
            borrowAdminService.confirmBorrowDetail(detail.getBorrowRequest().getId(), detailId);
            approved++;
        }

        for (UUID detailId : disapproveIds) {
            BorrowRequestDetail detail = findUndecidedDetail(detailId);
            borrowAdminService.disapproveBorrowDetail(
                    detail.getBorrowRequest().getId(), detailId, disapprovePayload);
            disapproved++;
        }

        log.info("Conflict resolved: approved={}, disapproved={}", approved, disapproved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Private helpers
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Tìm tất cả các cluster xung đột trong tập dòng của một thiết bị.
     * Cluster = tập dòng liên thông qua quan hệ "trùng thời gian" (BFS).
     */
    private List<ConflictGroupResponse> detectConflictClusters(
            List<BorrowRequestDetail> lines,
            Map<UUID, User> userMap) {

        Equipment equipment = equipmentRepository.findById(lines.get(0).getEquipment().getId())
                .orElse(lines.get(0).getEquipment());
        inventoryHelper.reconcileAvailableQuantity(equipment);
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
                    BorrowTimeWindowUtil.truncateToMinute(windowEnd));
            int slotSupply = Math.max(0, equipment.getTotalQuantity() - committed);
            int physicalAvailable = Math.max(0, equipment.getAvailableQuantity());
            // Duyệt conflict trừ kho vật lý — effectiveSupply = min(slot theo giờ, tồn thật).
            int effectiveSupply = Math.min(slotSupply, physicalAvailable);

            if (totalDemand <= effectiveSupply) continue; // enough stock — not a conflict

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
                    .totalQuantity(equipment.getTotalQuantity())
                    .availableQuantity(physicalAvailable)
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
                        otherReq.getExpectedBorrowDate(), otherReq.getExpectedReturnDate())) {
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
     * Tổng SL các dòng duyệt không được vượt {@code availableQuantity} (kho vật lý).
     * Gom theo equipment — một request có thể gồm nhiều thiết bị.
     */
    private void validateApproveQuantities(List<UUID> approveDetailIds) {
        Map<UUID, Integer> approvedQtyByEquipment = new HashMap<>();
        Map<UUID, String> equipmentNames = new HashMap<>();

        for (UUID detailId : approveDetailIds) {
            BorrowRequestDetail detail = findUndecidedDetail(detailId);
            Equipment equipment = equipmentRepository.findById(detail.getEquipment().getId())
                    .orElse(detail.getEquipment());
            UUID equipmentId = equipment.getId();
            approvedQtyByEquipment.merge(equipmentId, detail.getRequestedQuantity(), Integer::sum);
            equipmentNames.putIfAbsent(equipmentId, equipment.getName());
        }

        for (Map.Entry<UUID, Integer> entry : approvedQtyByEquipment.entrySet()) {
            UUID equipmentId = entry.getKey();
            int approvedQty = entry.getValue();
            Equipment equipment = equipmentRepository.findById(equipmentId).orElseThrow();
            int available = equipment.getAvailableQuantity();
            if (approvedQty > available) {
                throw new ConflictException(
                        "Tổng số lượng duyệt (" + approvedQty + ") vượt quá tồn khả dụng ("
                                + available + ") cho: " + equipmentNames.get(equipmentId)
                                + ". Vui lòng bỏ bớt dòng hoặc từ chối đơn không đủ slot.");
            }
        }
    }
}
