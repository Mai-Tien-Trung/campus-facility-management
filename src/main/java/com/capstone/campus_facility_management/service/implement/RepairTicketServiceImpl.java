package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.RepairTicketStatus;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.request.repair.AddRepairTicketItemsRequest;
import com.capstone.campus_facility_management.dto.request.repair.CreateRepairTicketRequest;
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
import com.capstone.campus_facility_management.service.RepairTicketService;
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

    @Override
    public RepairTicketResponse createTicket(CreateRepairTicketRequest request, UUID adminId) {
        RepairTicket ticket = RepairTicket.builder()
                .ticketCode(generateUniqueTicketCode())
                .title(request.getTitle().trim())
                .notes(blankToNull(request.getNotes()))
                .status(RepairTicketStatus.OPEN)
                .createdBy(adminId)
                .build();

        RepairTicket saved = repairTicketRepository.save(ticket);
        return toResponse(saved, List.of(), 0);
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
        return toResponse(ticket, toItemResponses(items), items.size());
    }

    @Override
    public RepairTicketResponse updateTicket(UUID ticketId, UpdateRepairTicketRequest request) {
        RepairTicket ticket = findTicketOrThrow(ticketId);
        assertTicketOpen(ticket);

        ticket.setTitle(request.getTitle().trim());
        ticket.setNotes(blankToNull(request.getNotes()));

        List<RepairTicketItem> items =
                repairTicketItemRepository.findByTicketIdOrderByCreatedAtAsc(ticketId);
        return toResponse(ticket, toItemResponses(items), items.size());
    }

    @Override
    public void deleteTicket(UUID ticketId) {
        RepairTicket ticket = findTicketOrThrow(ticketId);
        assertTicketOpen(ticket);
        ticket.setDeletedAt(OffsetDateTime.now());
    }

    // ── add helpers ──────────────────────────────────────────────────────────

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
            int damagedQty = equipment.getTotalQuantity() - equipment.getAvailableQuantity();
            if (qty > damagedQty) {
                throw new BadRequestException(
                        "Số lượng vượt quá số đơn vị hỏng/mất của " + equipment.getName()
                                + " (tối đa " + damagedQty + ").");
            }
        }

        List<UUID> alreadyOnTicket =
                repairTicketItemRepository.findQuantityEquipmentIdsOnOpenTickets(equipmentIds);
        if (!alreadyOnTicket.isEmpty()) {
            throw new ConflictException(
                    "Thiết bị BY_QUANTITY đã thuộc phiếu sửa chữa OPEN: " + alreadyOnTicket);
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
                .status(ticket.getStatus())
                .createdBy(ticket.getCreatedBy())
                .createdAt(ticket.getCreatedAt())
                .updatedAt(ticket.getUpdatedAt())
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
        Map<UUID, String> equipmentNames = equipmentRepository.findAllById(equipmentIds).stream()
                .collect(Collectors.toMap(Equipment::getId, Equipment::getName));

        return items.stream()
                .map(item -> RepairTicketItemResponse.builder()
                        .id(item.getId())
                        .ticketId(item.getTicketId())
                        .equipmentId(item.getEquipmentId())
                        .equipmentName(equipmentNames.get(item.getEquipmentId()))
                        .managementType(item.getManagementType())
                        .skuId(item.getSkuId())
                        .skuCode(item.getSkuCode())
                        .quantity(item.getQuantity())
                        .createdAt(item.getCreatedAt())
                        .build())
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
        int damaged = equipment.getTotalQuantity() - equipment.getAvailableQuantity();
        return EligibleRepairItemResponse.builder()
                .managementType(ManagementType.BY_QUANTITY)
                .equipmentId(equipment.getId())
                .equipmentName(equipment.getName())
                .totalQuantity(equipment.getTotalQuantity())
                .availableQuantity(equipment.getAvailableQuantity())
                .maxQuantity(Math.max(0, damaged))
                .build();
    }
}
