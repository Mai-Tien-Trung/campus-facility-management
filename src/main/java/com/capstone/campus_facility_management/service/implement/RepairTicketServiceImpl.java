package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.RepairItemResult;
import com.capstone.campus_facility_management.common.enums.RepairLineStatus;
import com.capstone.campus_facility_management.common.enums.RepairTicketPriority;
import com.capstone.campus_facility_management.common.enums.RepairTicketStatus;
import com.capstone.campus_facility_management.common.enums.RepairVendorType;
import com.capstone.campus_facility_management.common.enums.SkuLogSource;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.request.repair.AddRepairTicketItemsRequest;
import com.capstone.campus_facility_management.dto.request.repair.CreateRepairTicketRequest;
import com.capstone.campus_facility_management.dto.request.repair.UpdateRepairTicketItemResultRequest;
import com.capstone.campus_facility_management.dto.request.repair.UpdateRepairTicketRequest;
import com.capstone.campus_facility_management.dto.response.repair.EligibleRepairItemResponse;
import com.capstone.campus_facility_management.dto.response.repair.RepairTicketItemResponse;
import com.capstone.campus_facility_management.dto.response.repair.RepairTicketResponse;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.RepairTicket;
import com.capstone.campus_facility_management.entity.RepairTicketItem;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.RepairTicketItemRepository;
import com.capstone.campus_facility_management.repository.RepairTicketRepository;
import com.capstone.campus_facility_management.service.EquipmentService;
import com.capstone.campus_facility_management.service.RepairTicketService;
import com.capstone.campus_facility_management.service.SseNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class RepairTicketServiceImpl implements RepairTicketService {

    private static final DateTimeFormatter CODE_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final char[] CODE_ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RepairTicketRepository repairTicketRepository;
    private final RepairTicketItemRepository repairTicketItemRepository;
    private final EquipmentSkuRepository equipmentSkuRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentService equipmentService;
    private final SseNotificationService sseNotificationService;

    @Override
    public RepairTicketResponse createTicket(CreateRepairTicketRequest request, UUID adminId) {
        RepairTicketPriority priority = request.getPriority() != null
                ? request.getPriority()
                : RepairTicketPriority.NORMAL;
        RepairVendorType vendorType = request.getVendorType() != null
                ? request.getVendorType()
                : RepairVendorType.INTERNAL;
        String vendorName = blankToNull(request.getVendorName());
        if (vendorType == RepairVendorType.EXTERNAL && vendorName == null) {
            throw new BadRequestException("Vui lòng nhập tên đơn vị sửa khi chọn sửa ngoài.");
        }

        OffsetDateTime expectedStart = request.getExpectedStartAt() != null
                ? request.getExpectedStartAt()
                : OffsetDateTime.now();

        RepairTicket ticket = RepairTicket.builder()
                .ticketCode(generateUniqueTicketCode())
                .title(request.getTitle().trim())
                .notes(blankToNull(request.getNotes()))
                .priority(priority)
                .location(blankToNull(request.getLocation()))
                .expectedStartAt(expectedStart)
                .vendorType(vendorType)
                .vendorName(vendorName)
                .status(RepairTicketStatus.OPEN)
                .createdBy(adminId)
                .build();

        RepairTicket saved = repairTicketRepository.save(ticket);

        List<UUID> skuIds = dedupePreserveOrder(request.getSkuIds());
        Map<UUID, Integer> quantityByEquipment = mergeQuantityItems(request.getQuantityItems());
        if (!skuIds.isEmpty() || !quantityByEquipment.isEmpty()) {
            List<RepairTicketItem> toSave = new ArrayList<>();
            if (!skuIds.isEmpty()) {
                toSave.addAll(buildSerialItems(saved.getId(), skuIds));
            }
            if (!quantityByEquipment.isEmpty()) {
                toSave.addAll(buildQuantityItems(saved.getId(), quantityByEquipment));
            }
            repairTicketItemRepository.saveAll(toSave);
        }

        List<RepairTicketItem> items =
                repairTicketItemRepository.findByTicketIdOrderByCreatedAtAsc(saved.getId());
        notifyRepairTicketUpdated(saved.getId());
        return toResponse(saved, toItemResponses(items), items.size());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<RepairTicketResponse> getTickets(String keyword, Pageable pageable) {
        String kw = normalizeKeyword(keyword);
        return repairTicketRepository.search(kw, pageable)
                .map(ticket -> toResponse(
                        ticket,
                        null,
                        repairTicketItemRepository.countByTicketId(ticket.getId())));
    }

    @Override
    @Transactional(readOnly = true)
    public RepairTicketResponse getTicketDetail(UUID ticketId) {
        RepairTicket ticket = findTicketOrThrow(ticketId);
        List<RepairTicketItem> items =
                repairTicketItemRepository.findByTicketIdOrderByCreatedAtAsc(ticketId);
        return toResponse(ticket, toItemResponses(items), items.size());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<EligibleRepairItemResponse> getEligibleItems(
            ManagementType managementType, String keyword, Pageable pageable) {
        String kw = normalizeKeyword(keyword);
        ManagementType type = managementType != null ? managementType : ManagementType.BY_SERIAL;

        if (type == ManagementType.BY_QUANTITY) {
            return equipmentRepository.findEligibleQuantityForRepair(kw, pageable)
                    .map(this::toEligibleQuantityResponse);
        }
        if (type != ManagementType.BY_SERIAL) {
            throw new BadRequestException("managementType chỉ hỗ trợ BY_SERIAL hoặc BY_QUANTITY.");
        }
        return equipmentSkuRepository.findEligibleDamagedForRepair(kw, pageable)
                .map(this::toEligibleSerialResponse);
    }

    @Override
    public RepairTicketResponse addItems(UUID ticketId, AddRepairTicketItemsRequest request) {
        RepairTicket ticket = findTicketOrThrow(ticketId);
        assertTicketOpen(ticket);

        List<UUID> skuIds = dedupePreserveOrder(request.getSkuIds());
        Map<UUID, Integer> quantityByEquipment = mergeQuantityItems(request.getQuantityItems());

        if (skuIds.isEmpty() && quantityByEquipment.isEmpty()) {
            throw new BadRequestException(
                    "Cần chọn ít nhất một SKU (BY_SERIAL) hoặc một thiết bị theo số lượng.");
        }

        List<RepairTicketItem> toSave = new ArrayList<>();
        if (!skuIds.isEmpty()) {
            toSave.addAll(buildSerialItems(ticket.getId(), skuIds));
        }
        if (!quantityByEquipment.isEmpty()) {
            toSave.addAll(buildQuantityItems(ticket.getId(), quantityByEquipment));
        }

        repairTicketItemRepository.saveAll(toSave);

        List<RepairTicketItem> items =
                repairTicketItemRepository.findByTicketIdOrderByCreatedAtAsc(ticketId);
        notifyRepairTicketUpdated(ticketId);
        return toResponse(ticket, toItemResponses(items), items.size());
    }

    @Override
    public RepairTicketResponse removeItem(UUID ticketId, UUID itemId) {
        RepairTicket ticket = findTicketOrThrow(ticketId);
        assertTicketOpen(ticket);

        RepairTicketItem item = repairTicketItemRepository.findByIdAndTicketId(itemId, ticketId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy item " + itemId + " trong phiếu " + ticketId));

        repairTicketItemRepository.delete(item);

        List<RepairTicketItem> items =
                repairTicketItemRepository.findByTicketIdOrderByCreatedAtAsc(ticketId);
        notifyRepairTicketUpdated(ticketId);
        return toResponse(ticket, toItemResponses(items), items.size());
    }

    @Override
    public RepairTicketResponse updateTicket(UUID ticketId, UpdateRepairTicketRequest request) {
        RepairTicket ticket = findTicketOrThrow(ticketId);
        assertTicketOpen(ticket);

        ticket.setTitle(request.getTitle().trim());
        ticket.setNotes(blankToNull(request.getNotes()));
        if (request.getPriority() != null) {
            ticket.setPriority(request.getPriority());
        }
        if (request.getLocation() != null) {
            ticket.setLocation(blankToNull(request.getLocation()));
        }
        if (request.getExpectedStartAt() != null) {
            ticket.setExpectedStartAt(request.getExpectedStartAt());
        }
        if (request.getVendorType() != null) {
            ticket.setVendorType(request.getVendorType());
        }
        if (request.getVendorName() != null || request.getVendorType() != null) {
            String vendorName = blankToNull(request.getVendorName());
            RepairVendorType vendorType = ticket.getVendorType();
            if (vendorType == RepairVendorType.EXTERNAL && vendorName == null) {
                throw new BadRequestException("Vui lòng nhập tên đơn vị sửa khi chọn sửa ngoài.");
            }
            ticket.setVendorName(vendorName);
        }

        List<RepairTicketItem> items =
                repairTicketItemRepository.findByTicketIdOrderByCreatedAtAsc(ticketId);
        notifyRepairTicketUpdated(ticketId);
        return toResponse(ticket, toItemResponses(items), items.size());
    }

    @Override
    public void deleteTicket(UUID ticketId) {
        RepairTicket ticket = findTicketOrThrow(ticketId);
        assertTicketOpen(ticket);
        ticket.setDeletedAt(OffsetDateTime.now());
        notifyRepairTicketUpdated(ticketId);
    }

    @Override
    public RepairTicketResponse startRepair(UUID ticketId, UUID adminId) {
        RepairTicket ticket = findTicketOrThrow(ticketId);
        if (ticket.getStatus() != RepairTicketStatus.OPEN) {
            throw new BadRequestException(
                    "Chỉ được bắt đầu sửa chữa khi phiếu OPEN. Status hiện tại: " + ticket.getStatus());
        }

        List<RepairTicketItem> items =
                repairTicketItemRepository.findByTicketIdOrderByCreatedAtAsc(ticketId);
        if (items.isEmpty()) {
            throw new BadRequestException("Phiếu chưa có thiết bị — không thể bắt đầu sửa chữa.");
        }

        Map<UUID, Equipment> equipmentById = loadEquipmentsForItems(items);

        for (RepairTicketItem item : items) {
            if (item.getManagementType() == ManagementType.BY_SERIAL) {
                startRepairSerialItem(item, adminId);
            } else {
                validateQuantityItemStillEligible(item, equipmentById.get(item.getEquipmentId()));
            }
            item.setLineStatus(RepairLineStatus.IN_REPAIR);
        }

        ticket.setStatus(RepairTicketStatus.IN_REPAIR);
        notifyRepairTicketUpdated(ticketId);
        return toResponse(ticket, toItemResponses(items), items.size());
    }

    @Override
    public RepairTicketResponse updateRepairItemResult(
            UUID ticketId,
            UUID itemId,
            UpdateRepairTicketItemResultRequest request,
            UUID adminId) {

        RepairTicket ticket = findTicketOrThrow(ticketId);
        if (ticket.getStatus() != RepairTicketStatus.IN_REPAIR) {
            throw new BadRequestException(
                    "Chỉ được ghi kết quả khi phiếu IN_REPAIR. Status hiện tại: " + ticket.getStatus());
        }

        RepairTicketItem item = repairTicketItemRepository.findByIdAndTicketId(itemId, ticketId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy item " + itemId + " trong phiếu " + ticketId));

        if (item.getLineStatus() == RepairLineStatus.REPAIRED
                || item.getLineStatus() == RepairLineStatus.UNREPAIRABLE) {
            throw new ConflictException("Dòng đã có kết quả — không thể ghi lại.");
        }
        if (item.getLineStatus() != RepairLineStatus.IN_REPAIR) {
            throw new BadRequestException(
                    "Dòng chưa ở trạng thái IN_REPAIR. lineStatus hiện tại: " + item.getLineStatus());
        }

        RepairLineStatus lineStatus = request.getResult() == RepairItemResult.REPAIRED
                ? RepairLineStatus.REPAIRED
                : RepairLineStatus.UNREPAIRABLE;

        if (item.getManagementType() == ManagementType.BY_SERIAL) {
            resolveSerialItemResult(item, request, adminId);
        } else if (item.getManagementType() == ManagementType.BY_QUANTITY) {
            equipmentService.applyQuantityRepairResult(
                    item.getEquipmentId(),
                    item.getQuantity(),
                    request.getResult(),
                    adminId,
                    blankToNull(request.getRepairNote()));
        } else {
            throw new BadRequestException("Loại quản lý không hỗ trợ ghi kết quả.");
        }

        OffsetDateTime now = OffsetDateTime.now();
        item.setLineStatus(lineStatus);
        item.setRepairNote(blankToNull(request.getRepairNote()));
        item.setResolvedBy(adminId);
        item.setResolvedAt(now);

        List<RepairTicketItem> allItems =
                repairTicketItemRepository.findByTicketIdOrderByCreatedAtAsc(ticketId);
        if (allItems.stream().allMatch(this::isTerminalLineStatus)) {
            ticket.setStatus(RepairTicketStatus.CLOSED);
            ticket.setClosedAt(now);
        }

        notifyRepairTicketUpdated(ticketId);
        return toResponse(ticket, toItemResponses(allItems), allItems.size());
    }

    private void resolveSerialItemResult(
            RepairTicketItem item,
            UpdateRepairTicketItemResultRequest request,
            UUID adminId) {

        if (item.getSkuId() == null) {
            throw new BadRequestException("Dòng BY_SERIAL thiếu skuId.");
        }

        EquipmentSku sku = equipmentSkuRepository.findById(item.getSkuId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy SKU: " + item.getSkuId()));
        if (sku.getStatus() != SkuStatus.MAINTENANCE) {
            throw new ConflictException(
                    "SKU " + item.getSkuCode() + " không còn MAINTENANCE (hiện tại: "
                            + sku.getStatus() + ").");
        }

        SkuStatus targetStatus;
        SkuLogSource logSource;
        if (request.getResult() == RepairItemResult.REPAIRED) {
            targetStatus = SkuStatus.AVAILABLE;
            logSource = SkuLogSource.REPAIR_RESOLVED;
        } else {
            targetStatus = SkuStatus.FOR_SALE;
            logSource = SkuLogSource.REPAIR_UNREPAIRABLE;
        }

        equipmentService.applyWarehouseSkuStatus(
                item.getSkuId(),
                targetStatus,
                logSource,
                adminId,
                blankToNull(request.getRepairNote()));
    }

    // ── add helpers ──────────────────────────────────────────────────────────

    private void startRepairSerialItem(RepairTicketItem item, UUID adminId) {
        EquipmentSku sku = equipmentSkuRepository.findById(item.getSkuId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy SKU: " + item.getSkuId()));
        if (sku.getStatus() != SkuStatus.DAMAGED) {
            throw new ConflictException(
                    "SKU " + item.getSkuCode() + " không còn DAMAGED (hiện tại: "
                            + sku.getStatus() + ").");
        }
        equipmentService.applyWarehouseSkuStatus(
                item.getSkuId(),
                SkuStatus.MAINTENANCE,
                SkuLogSource.REPAIR_STARTED,
                adminId,
                "Bắt đầu sửa chữa — phiếu " + item.getTicketId());
    }

    private void validateQuantityItemStillEligible(RepairTicketItem item, Equipment equipment) {
        if (equipment == null) {
            throw new ResourceNotFoundException(
                    "Không tìm thấy thiết bị: " + item.getEquipmentId());
        }
        int repairablePool = computeRepairablePool(equipment);
        if (item.getQuantity() > repairablePool) {
            throw new ConflictException(
                    "Thiết bị " + equipment.getName()
                            + " không còn đủ đơn vị trong pool sửa chữa (cần "
                            + item.getQuantity() + ", còn " + repairablePool + ").");
        }
    }

    private static int computeRepairablePool(Equipment equipment) {
        return EquipmentServiceImpl.computeRepairablePool(equipment);
    }

    private Map<UUID, Equipment> loadEquipmentsForItems(List<RepairTicketItem> items) {
        Set<UUID> equipmentIds = items.stream()
                .filter(i -> i.getManagementType() == ManagementType.BY_QUANTITY)
                .map(RepairTicketItem::getEquipmentId)
                .collect(Collectors.toSet());
        if (equipmentIds.isEmpty()) {
            return Map.of();
        }
        return equipmentRepository.findAllById(equipmentIds).stream()
                .collect(Collectors.toMap(Equipment::getId, Function.identity()));
    }

    private boolean isTerminalLineStatus(RepairTicketItem item) {
        return item.getLineStatus() == RepairLineStatus.REPAIRED
                || item.getLineStatus() == RepairLineStatus.UNREPAIRABLE;
    }

    private List<RepairTicketItem> buildSerialItems(UUID ticketId, List<UUID> skuIds) {
        List<EquipmentSku> skus = equipmentSkuRepository.findAllById(skuIds);
        Map<UUID, EquipmentSku> skuById = skus.stream()
                .collect(Collectors.toMap(EquipmentSku::getId, Function.identity()));

        List<UUID> missing = skuIds.stream()
                .filter(id -> !skuById.containsKey(id))
                .toList();
        if (!missing.isEmpty()) {
            throw new ResourceNotFoundException("Không tìm thấy SKU: " + missing);
        }

        List<UUID> notDamaged = skuIds.stream()
                .filter(id -> skuById.get(id).getStatus() != SkuStatus.DAMAGED)
                .toList();
        if (!notDamaged.isEmpty()) {
            throw new BadRequestException(
                    "Chỉ được thêm SKU ở trạng thái DAMAGED. Không hợp lệ: " + notDamaged);
        }

        List<UUID> alreadyOnTicket =
                repairTicketItemRepository.findSkuIdsOnOpenTickets(skuIds);
        if (!alreadyOnTicket.isEmpty()) {
            throw new ConflictException(
                    "SKU đã thuộc phiếu sửa chữa OPEN khác hoặc phiếu này: " + alreadyOnTicket);
        }

        List<RepairTicketItem> items = new ArrayList<>(skuIds.size());
        for (UUID skuId : skuIds) {
            EquipmentSku sku = skuById.get(skuId);
            items.add(RepairTicketItem.builder()
                    .ticketId(ticketId)
                    .equipmentId(sku.getEquipment().getId())
                    .managementType(ManagementType.BY_SERIAL)
                    .skuId(sku.getId())
                    .skuCode(sku.getSkuCode())
                    .quantity(1)
                    .build());
        }
        return items;
    }

    private List<RepairTicketItem> buildQuantityItems(
            UUID ticketId, Map<UUID, Integer> quantityByEquipment) {
        List<UUID> equipmentIds = new ArrayList<>(quantityByEquipment.keySet());
        List<Equipment> equipments = equipmentRepository.findAllById(equipmentIds);
        Map<UUID, Equipment> byId = equipments.stream()
                .collect(Collectors.toMap(Equipment::getId, Function.identity()));

        List<UUID> missing = equipmentIds.stream()
                .filter(id -> !byId.containsKey(id))
                .toList();
        if (!missing.isEmpty()) {
            throw new ResourceNotFoundException("Không tìm thấy thiết bị: " + missing);
        }

        for (UUID equipmentId : equipmentIds) {
            Equipment equipment = byId.get(equipmentId);
            if (equipment.getManagementType() != ManagementType.BY_QUANTITY) {
                throw new BadRequestException(
                        "Thiết bị " + equipment.getName() + " không phải BY_QUANTITY.");
            }
            int qty = quantityByEquipment.get(equipmentId);
            if (qty < 1) {
                throw new BadRequestException(
                        "Số lượng phải >= 1 cho thiết bị " + equipment.getName() + ".");
            }
            int repairablePool = computeRepairablePool(equipment);
            if (qty > repairablePool) {
                throw new BadRequestException(
                        "Số lượng vượt quá pool sửa chữa của " + equipment.getName()
                                + " (tối đa " + repairablePool + ").");
            }
        }

        List<UUID> alreadyOnTicket =
                repairTicketItemRepository.findQuantityEquipmentIdsOnActiveTickets(equipmentIds);
        if (!alreadyOnTicket.isEmpty()) {
            throw new ConflictException(
                    "Thiết bị BY_QUANTITY đã thuộc phiếu sửa chữa OPEN/IN_REPAIR: "
                            + alreadyOnTicket);
        }

        List<RepairTicketItem> items = new ArrayList<>(equipmentIds.size());
        for (UUID equipmentId : equipmentIds) {
            items.add(RepairTicketItem.builder()
                    .ticketId(ticketId)
                    .equipmentId(equipmentId)
                    .managementType(ManagementType.BY_QUANTITY)
                    .skuId(null)
                    .skuCode(null)
                    .quantity(quantityByEquipment.get(equipmentId))
                    .build());
        }
        return items;
    }

    private static Map<UUID, Integer> mergeQuantityItems(
            List<AddRepairTicketItemsRequest.QuantityItem> quantityItems) {
        Map<UUID, Integer> merged = new LinkedHashMap<>();
        if (quantityItems == null) {
            return merged;
        }
        for (AddRepairTicketItemsRequest.QuantityItem item : quantityItems) {
            if (item == null || item.getEquipmentId() == null) {
                continue;
            }
            merged.merge(item.getEquipmentId(), item.getQuantity(), Integer::sum);
        }
        return merged;
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private RepairTicket findTicketOrThrow(UUID ticketId) {
        return repairTicketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy phiếu sửa chữa: " + ticketId));
    }

    private void assertTicketOpen(RepairTicket ticket) {
        if (ticket.getStatus() != RepairTicketStatus.OPEN) {
            throw new BadRequestException(
                    "Chỉ được chỉnh sửa item khi phiếu đang OPEN. Status hiện tại: "
                            + ticket.getStatus());
        }
    }

    private String generateUniqueTicketCode() {
        for (int attempt = 0; attempt < 3; attempt++) {
            String code = "RP-"
                    + ZonedDateTime.now(ZoneOffset.UTC).format(CODE_TIME)
                    + "-"
                    + randomSuffix(4);
            if (!repairTicketRepository.existsByTicketCode(code)) {
                return code;
            }
        }
        return "RP-"
                + ZonedDateTime.now(ZoneOffset.UTC).format(CODE_TIME)
                + "-"
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private static String randomSuffix(int length) {
        char[] buf = new char[length];
        for (int i = 0; i < length; i++) {
            buf[i] = CODE_ALPHABET[RANDOM.nextInt(CODE_ALPHABET.length)];
        }
        return new String(buf);
    }

    private static String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String trimmed = keyword.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static List<UUID> dedupePreserveOrder(List<UUID> skuIds) {
        if (skuIds == null) {
            return List.of();
        }
        Set<UUID> seen = new LinkedHashSet<>();
        for (UUID id : skuIds) {
            if (id != null) {
                seen.add(id);
            }
        }
        return new ArrayList<>(seen);
    }

    private RepairTicketResponse toResponse(
            RepairTicket ticket,
            List<RepairTicketItemResponse> items,
            long itemCount) {
        return RepairTicketResponse.builder()
                .id(ticket.getId())
                .ticketCode(ticket.getTicketCode())
                .title(ticket.getTitle())
                .notes(ticket.getNotes())
                .priority(ticket.getPriority())
                .location(ticket.getLocation())
                .expectedStartAt(ticket.getExpectedStartAt())
                .vendorType(ticket.getVendorType())
                .vendorName(ticket.getVendorName())
                .status(ticket.getStatus())
                .createdBy(ticket.getCreatedBy())
                .createdAt(ticket.getCreatedAt())
                .updatedAt(ticket.getUpdatedAt())
                .closedAt(ticket.getClosedAt())
                .itemCount(itemCount)
                .items(items)
                .build();
    }

    private List<RepairTicketItemResponse> toItemResponses(List<RepairTicketItem> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        Set<UUID> equipmentIds = items.stream()
                .map(RepairTicketItem::getEquipmentId)
                .collect(Collectors.toSet());
        List<Equipment> equipments = equipmentRepository.findAllById(equipmentIds);
        Map<UUID, Equipment> equipmentById = equipments.stream()
                .collect(Collectors.toMap(Equipment::getId, Function.identity()));
        Map<UUID, String> equipmentNames = equipments.stream()
                .collect(Collectors.toMap(Equipment::getId, Equipment::getName));

        Set<UUID> skuIds = items.stream()
                .map(RepairTicketItem::getSkuId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        Map<UUID, SkuStatus> skuStatusById = skuIds.isEmpty()
                ? Map.of()
                : equipmentSkuRepository.findAllById(skuIds).stream()
                        .collect(Collectors.toMap(EquipmentSku::getId, EquipmentSku::getStatus));

        return items.stream()
                .map(item -> {
                    Equipment equipment = equipmentById.get(item.getEquipmentId());
                    return RepairTicketItemResponse.builder()
                        .id(item.getId())
                        .ticketId(item.getTicketId())
                        .equipmentId(item.getEquipmentId())
                        .equipmentName(equipmentNames.get(item.getEquipmentId()))
                        .managementType(item.getManagementType())
                        .skuId(item.getSkuId())
                        .skuCode(item.getSkuCode())
                        .quantity(item.getQuantity())
                        .lineStatus(item.getLineStatus())
                        .repairNote(item.getRepairNote())
                        .resolvedBy(item.getResolvedBy())
                        .resolvedAt(item.getResolvedAt())
                        .skuStatus(item.getSkuId() != null
                                ? skuStatusById.get(item.getSkuId())
                                : null)
                        .equipmentAvailableQuantity(
                                equipment != null && item.getManagementType() == ManagementType.BY_QUANTITY
                                        ? equipment.getAvailableQuantity()
                                        : null)
                        .equipmentForSaleQuantity(
                                equipment != null && item.getManagementType() == ManagementType.BY_QUANTITY
                                        ? equipment.getForSaleQuantity()
                                        : null)
                        .createdAt(item.getCreatedAt())
                        .build();
                })
                .toList();
    }

    private EligibleRepairItemResponse toEligibleSerialResponse(EquipmentSku sku) {
        Equipment equipment = sku.getEquipment();
        return EligibleRepairItemResponse.builder()
                .managementType(ManagementType.BY_SERIAL)
                .equipmentId(equipment.getId())
                .equipmentName(equipment.getName())
                .skuId(sku.getId())
                .skuCode(sku.getSkuCode())
                .status(sku.getStatus())
                .build();
    }

    private EligibleRepairItemResponse toEligibleQuantityResponse(Equipment equipment) {
        int repairablePool = computeRepairablePool(equipment);
        return EligibleRepairItemResponse.builder()
                .managementType(ManagementType.BY_QUANTITY)
                .equipmentId(equipment.getId())
                .equipmentName(equipment.getName())
                .totalQuantity(equipment.getTotalQuantity())
                .availableQuantity(equipment.getAvailableQuantity())
                .maxQuantity(Math.max(0, repairablePool))
                .build();
    }

    /** SSE-only — admin pages refetch ticket list/detail without persisting in-app notification. */
    private void notifyRepairTicketUpdated(UUID ticketId) {
        sseNotificationService.sendToAllAdmins(
                "REPAIR_TICKET_UPDATED",
                Map.of("ticketId", ticketId.toString()));
    }
}
