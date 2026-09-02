package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SaleTicketStatus;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.request.sale.AddSaleTicketItemsRequest;
import com.capstone.campus_facility_management.dto.request.sale.CompleteSaleTicketRequest;
import com.capstone.campus_facility_management.dto.request.sale.CreateSaleTicketRequest;
import com.capstone.campus_facility_management.dto.request.sale.UpdateSaleTicketItemRequest;
import com.capstone.campus_facility_management.dto.request.sale.UpdateSaleTicketItemRequest;
import com.capstone.campus_facility_management.dto.request.sale.UpdateSaleTicketRequest;
import com.capstone.campus_facility_management.dto.response.sale.EligibleSaleItemResponse;
import com.capstone.campus_facility_management.dto.response.sale.SaleTicketItemResponse;
import com.capstone.campus_facility_management.dto.response.sale.SaleTicketResponse;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.LiquidationRecord;
import com.capstone.campus_facility_management.entity.SaleTicket;
import com.capstone.campus_facility_management.entity.SaleTicketItem;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.LiquidationRecordRepository;
import com.capstone.campus_facility_management.repository.SaleTicketItemRepository;
import com.capstone.campus_facility_management.repository.SaleTicketRepository;
import com.capstone.campus_facility_management.service.EquipmentService;
import com.capstone.campus_facility_management.service.SaleTicketService;
import com.capstone.campus_facility_management.service.SseNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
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
public class SaleTicketServiceImpl implements SaleTicketService {

    private static final DateTimeFormatter CODE_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final char[] CODE_ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SaleTicketRepository saleTicketRepository;
    private final SaleTicketItemRepository saleTicketItemRepository;
    private final LiquidationRecordRepository liquidationRecordRepository;
    private final EquipmentSkuRepository equipmentSkuRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentService equipmentService;
    private final SseNotificationService sseNotificationService;

    @Override
    public SaleTicketResponse createTicket(CreateSaleTicketRequest request, UUID adminId) {
        OffsetDateTime soldAt = request.getSoldAt() != null
                ? request.getSoldAt()
                : OffsetDateTime.now();

        SaleTicket ticket = SaleTicket.builder()
                .ticketCode(generateUniqueTicketCode())
                .title(request.getTitle().trim())
                .buyer(blankToNull(request.getBuyer()))
                .soldAt(soldAt)
                .totalSalePrice(request.getTotalSalePrice())
                .notes(blankToNull(request.getNotes()))
                .status(SaleTicketStatus.OPEN)
                .createdBy(adminId)
                .build();
        SaleTicket saved = saleTicketRepository.save(ticket);

        AddSaleTicketItemsRequest itemsReq = new AddSaleTicketItemsRequest();
        itemsReq.setSkuIds(request.getSkuIds());
        itemsReq.setSerialItems(request.getSerialItems());
        itemsReq.setQuantityItems(request.getQuantityItems());

        List<UUID> skuIds = dedupePreserveOrder(request.getSkuIds());
        List<SerialLine> serialLines = resolveSerialLines(itemsReq, skuIds);
        List<QuantityLine> quantityLines = mergeQuantityItems(request.getQuantityItems());

        if (!serialLines.isEmpty() || !quantityLines.isEmpty()) {
            List<SaleTicketItem> toSave = new ArrayList<>();
            if (!serialLines.isEmpty()) {
                toSave.addAll(buildSerialItems(saved.getId(), serialLines));
            }
            if (!quantityLines.isEmpty()) {
                toSave.addAll(buildQuantityItems(saved.getId(), quantityLines));
            }
            saleTicketItemRepository.saveAll(toSave);
        }

        List<SaleTicketItem> items = saleTicketItemRepository.findByTicketIdOrderByCreatedAtAsc(saved.getId());
        notifySaleTicketUpdated(saved.getId());
        return toResponse(saved, toItemResponses(items), items.size());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<SaleTicketResponse> getTickets(
            String keyword, SaleTicketStatus status, Pageable pageable) {
        return saleTicketRepository.search(normalizeKeyword(keyword), status, pageable)
                .map(t -> toResponse(t, null, saleTicketItemRepository.countByTicketId(t.getId())));
    }

    @Override
    @Transactional(readOnly = true)
    public SaleTicketResponse getTicketDetail(UUID ticketId) {
        SaleTicket ticket = findTicketOrThrow(ticketId);
        List<SaleTicketItem> items = saleTicketItemRepository.findByTicketIdOrderByCreatedAtAsc(ticketId);
        return toResponse(ticket, toItemResponses(items), items.size());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<EligibleSaleItemResponse> getEligibleItems(
            ManagementType managementType, String keyword, Pageable pageable) {
        String kw = normalizeKeyword(keyword);
        ManagementType type = managementType != null ? managementType : ManagementType.BY_SERIAL;
        if (type == ManagementType.BY_QUANTITY) {
            return equipmentRepository.findEligibleQuantityForSale(kw, pageable)
                    .map(this::toEligibleQuantityResponse);
        }
        if (type != ManagementType.BY_SERIAL) {
            throw new BadRequestException("managementType chỉ hỗ trợ BY_SERIAL hoặc BY_QUANTITY.");
        }
        return equipmentSkuRepository.findEligibleForSaleSerial(kw, pageable)
                .map(this::toEligibleSerialResponse);
    }

    @Override
    public SaleTicketResponse addItems(UUID ticketId, AddSaleTicketItemsRequest request) {
        SaleTicket ticket = findTicketOrThrow(ticketId);
        assertTicketOpen(ticket);

        List<UUID> skuIds = dedupePreserveOrder(request.getSkuIds());
        List<SerialLine> serialLines = resolveSerialLines(request, skuIds);
        List<QuantityLine> quantityLines = mergeQuantityItems(request.getQuantityItems());

        if (serialLines.isEmpty() && quantityLines.isEmpty()) {
            throw new BadRequestException(
                    "Cần chọn ít nhất một SKU (BY_SERIAL) hoặc một thiết bị theo số lượng.");
        }

        List<SaleTicketItem> toSave = new ArrayList<>();
        if (!serialLines.isEmpty()) {
            toSave.addAll(buildSerialItems(ticket.getId(), serialLines));
        }
        if (!quantityLines.isEmpty()) {
            toSave.addAll(buildQuantityItems(ticket.getId(), quantityLines));
        }
        saleTicketItemRepository.saveAll(toSave);

        List<SaleTicketItem> items = saleTicketItemRepository.findByTicketIdOrderByCreatedAtAsc(ticketId);
        notifySaleTicketUpdated(ticketId);
        return toResponse(ticket, toItemResponses(items), items.size());
    }

    @Override
    public SaleTicketResponse removeItem(UUID ticketId, UUID itemId) {
        SaleTicket ticket = findTicketOrThrow(ticketId);
        assertTicketOpen(ticket);

        SaleTicketItem item = saleTicketItemRepository.findByIdAndTicketId(itemId, ticketId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy item " + itemId + " trong phiếu " + ticketId));
        saleTicketItemRepository.delete(item);

        List<SaleTicketItem> items = saleTicketItemRepository.findByTicketIdOrderByCreatedAtAsc(ticketId);
        notifySaleTicketUpdated(ticketId);
        return toResponse(ticket, toItemResponses(items), items.size());
    }

    @Override
    public SaleTicketResponse updateItem(
            UUID ticketId, UUID itemId, UpdateSaleTicketItemRequest request) {
        SaleTicket ticket = findTicketOrThrow(ticketId);
        assertTicketOpen(ticket);

        SaleTicketItem item = saleTicketItemRepository.findByIdAndTicketId(itemId, ticketId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy item " + itemId + " trong phiếu " + ticketId));
        item.setLineSalePrice(request.getLineSalePrice());

        List<SaleTicketItem> items = saleTicketItemRepository.findByTicketIdOrderByCreatedAtAsc(ticketId);
        notifySaleTicketUpdated(ticketId);
        return toResponse(ticket, toItemResponses(items), items.size());
    }

    @Override
    public SaleTicketResponse updateTicket(UUID ticketId, UpdateSaleTicketRequest request) {
        SaleTicket ticket = findTicketOrThrow(ticketId);
        assertTicketOpen(ticket);

        ticket.setTitle(request.getTitle().trim());
        ticket.setBuyer(blankToNull(request.getBuyer()));
        ticket.setSoldAt(request.getSoldAt());
        ticket.setTotalSalePrice(request.getTotalSalePrice());
        ticket.setNotes(blankToNull(request.getNotes()));

        List<SaleTicketItem> items = saleTicketItemRepository.findByTicketIdOrderByCreatedAtAsc(ticketId);
        notifySaleTicketUpdated(ticketId);
        return toResponse(ticket, toItemResponses(items), items.size());
    }

    @Override
    public void deleteTicket(UUID ticketId) {
        SaleTicket ticket = findTicketOrThrow(ticketId);
        assertTicketOpen(ticket);
        ticket.setDeletedAt(OffsetDateTime.now());
        notifySaleTicketUpdated(ticketId);
    }

    @Override
    public SaleTicketResponse completeTicket(
            UUID ticketId, CompleteSaleTicketRequest request, UUID adminId) {

        SaleTicket ticket = findTicketOrThrow(ticketId);
        if (ticket.getStatus() != SaleTicketStatus.OPEN) {
            throw new BadRequestException(
                    "Chỉ được hoàn tất phiếu OPEN. Status hiện tại: " + ticket.getStatus());
        }

        List<SaleTicketItem> items = saleTicketItemRepository.findByTicketIdOrderByCreatedAtAsc(ticketId);
        if (items.isEmpty()) {
            throw new BadRequestException("Phiếu chưa có thiết bị — không thể hoàn tất bán.");
        }

        if (request != null) {
            if (request.getBuyer() != null) {
                ticket.setBuyer(blankToNull(request.getBuyer()));
            }
            if (request.getSoldAt() != null) {
                ticket.setSoldAt(request.getSoldAt());
            }
            if (request.getTotalSalePrice() != null) {
                ticket.setTotalSalePrice(request.getTotalSalePrice());
            }
            if (request.getNotes() != null) {
                ticket.setNotes(blankToNull(request.getNotes()));
            }
        }

        OffsetDateTime soldAt = ticket.getSoldAt() != null ? ticket.getSoldAt() : OffsetDateTime.now();
        ticket.setSoldAt(soldAt);
        String ticketNotes = ticket.getNotes();
        String auditNotePrefix = "Thanh lý phiếu " + ticket.getTicketCode();

        for (SaleTicketItem item : items) {
            String lineNote = auditNotePrefix
                    + (item.getSkuCode() != null ? " — SKU " + item.getSkuCode() : "")
                    + (ticketNotes != null ? " — " + ticketNotes : "");

            if (item.getManagementType() == ManagementType.BY_SERIAL) {
                equipmentService.liquidateForSaleSku(item.getSkuId(), adminId, lineNote);
            } else {
                Equipment equipment = equipmentRepository.findById(item.getEquipmentId())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Không tìm thấy thiết bị: " + item.getEquipmentId()));
                if (item.getQuantity() > equipment.getForSaleQuantity()) {
                    throw new ConflictException(
                            "Thiết bị " + equipment.getName()
                                    + " không còn đủ chờ bán (cần "
                                    + item.getQuantity() + ", còn "
                                    + equipment.getForSaleQuantity() + ").");
                }
                equipmentService.liquidateForSaleQuantity(
                        item.getEquipmentId(), item.getQuantity(), adminId, lineNote);
            }

            liquidationRecordRepository.save(LiquidationRecord.builder()
                    .saleTicketId(ticket.getId())
                    .saleTicketItemId(item.getId())
                    .managementType(item.getManagementType())
                    .equipmentId(item.getEquipmentId())
                    .skuId(item.getSkuId())
                    .skuCode(item.getSkuCode())
                    .quantity(item.getQuantity())
                    .salePrice(item.getLineSalePrice())
                    .buyer(ticket.getBuyer())
                    .soldAt(soldAt)
                    .notes(ticketNotes)
                    .createdBy(adminId)
                    .build());
        }

        OffsetDateTime now = OffsetDateTime.now();
        ticket.setStatus(SaleTicketStatus.COMPLETED);
        ticket.setCompletedAt(now);

        notifySaleTicketUpdated(ticketId);
        return toResponse(ticket, toItemResponses(items), items.size());
    }

    private record SerialLine(UUID skuId, BigDecimal lineSalePrice) {}

    private record QuantityLine(UUID equipmentId, int quantity, BigDecimal lineSalePrice) {}

    private List<SaleTicketItem> buildSerialItems(UUID ticketId, List<SerialLine> serialLines) {
        List<UUID> skuIds = serialLines.stream().map(SerialLine::skuId).toList();
        List<EquipmentSku> skus = equipmentSkuRepository.findAllById(skuIds);
        Map<UUID, EquipmentSku> skuById = skus.stream()
                .collect(Collectors.toMap(EquipmentSku::getId, Function.identity()));

        List<UUID> missing = skuIds.stream().filter(id -> !skuById.containsKey(id)).toList();
        if (!missing.isEmpty()) {
            throw new ResourceNotFoundException("Không tìm thấy SKU: " + missing);
        }

        List<UUID> notForSale = skuIds.stream()
                .filter(id -> skuById.get(id).getStatus() != SkuStatus.FOR_SALE)
                .toList();
        if (!notForSale.isEmpty()) {
            throw new BadRequestException(
                    "Chỉ được thêm SKU FOR_SALE. Không hợp lệ: " + notForSale);
        }

        List<UUID> alreadyOnTicket = saleTicketItemRepository.findSkuIdsOnOpenTickets(skuIds);
        if (!alreadyOnTicket.isEmpty()) {
            throw new ConflictException(
                    "SKU đã thuộc phiếu bán OPEN khác: " + alreadyOnTicket);
        }

        List<SaleTicketItem> result = new ArrayList<>(serialLines.size());
        for (SerialLine line : serialLines) {
            EquipmentSku sku = skuById.get(line.skuId());
            result.add(SaleTicketItem.builder()
                    .ticketId(ticketId)
                    .equipmentId(sku.getEquipment().getId())
                    .managementType(ManagementType.BY_SERIAL)
                    .skuId(sku.getId())
                    .skuCode(sku.getSkuCode())
                    .quantity(1)
                    .lineSalePrice(line.lineSalePrice())
                    .build());
        }
        return result;
    }

    private List<SaleTicketItem> buildQuantityItems(UUID ticketId, List<QuantityLine> lines) {
        List<UUID> equipmentIds = lines.stream().map(QuantityLine::equipmentId).toList();
        Map<UUID, Equipment> byId = equipmentRepository.findAllById(equipmentIds).stream()
                .collect(Collectors.toMap(Equipment::getId, Function.identity()));

        for (QuantityLine line : lines) {
            Equipment equipment = byId.get(line.equipmentId());
            if (equipment == null) {
                throw new ResourceNotFoundException("Không tìm thấy thiết bị: " + line.equipmentId());
            }
            if (equipment.getManagementType() != ManagementType.BY_QUANTITY) {
                throw new BadRequestException(
                        "Thiết bị " + equipment.getName() + " không phải BY_QUANTITY.");
            }
            if (line.quantity() > equipment.getForSaleQuantity()) {
                throw new BadRequestException(
                        "Số lượng vượt quá chờ bán của " + equipment.getName()
                                + " (tối đa " + equipment.getForSaleQuantity() + ").");
            }
        }

        List<UUID> alreadyOnTicket =
                saleTicketItemRepository.findQuantityEquipmentIdsOnOpenTickets(equipmentIds);
        if (!alreadyOnTicket.isEmpty()) {
            throw new ConflictException(
                    "Thiết bị BY_QUANTITY đã thuộc phiếu bán OPEN: " + alreadyOnTicket);
        }

        List<SaleTicketItem> result = new ArrayList<>(lines.size());
        for (QuantityLine line : lines) {
            result.add(SaleTicketItem.builder()
                    .ticketId(ticketId)
                    .equipmentId(line.equipmentId())
                    .managementType(ManagementType.BY_QUANTITY)
                    .quantity(line.quantity())
                    .lineSalePrice(line.lineSalePrice())
                    .build());
        }
        return result;
    }

    private static List<QuantityLine> mergeQuantityItems(
            List<AddSaleTicketItemsRequest.QuantityItem> quantityItems) {
        Map<UUID, QuantityLine> merged = new LinkedHashMap<>();
        if (quantityItems == null) {
            return List.of();
        }
        for (AddSaleTicketItemsRequest.QuantityItem item : quantityItems) {
            if (item == null || item.getEquipmentId() == null) {
                continue;
            }
            merged.merge(
                    item.getEquipmentId(),
                    new QuantityLine(item.getEquipmentId(), item.getQuantity(), item.getLineSalePrice()),
                    (a, b) -> new QuantityLine(
                            a.equipmentId(),
                            a.quantity() + b.quantity(),
                            b.lineSalePrice() != null ? b.lineSalePrice() : a.lineSalePrice()));
        }
        return new ArrayList<>(merged.values());
    }

    private static List<SerialLine> resolveSerialLines(
            AddSaleTicketItemsRequest request, List<UUID> legacySkuIds) {
        Map<UUID, SerialLine> merged = new LinkedHashMap<>();
        if (request.getSerialItems() != null) {
            for (AddSaleTicketItemsRequest.SerialItem item : request.getSerialItems()) {
                if (item == null || item.getSkuId() == null) {
                    continue;
                }
                merged.put(
                        item.getSkuId(),
                        new SerialLine(item.getSkuId(), item.getLineSalePrice()));
            }
        }
        if (merged.isEmpty()) {
            for (UUID skuId : legacySkuIds) {
                merged.putIfAbsent(skuId, new SerialLine(skuId, null));
            }
        }
        return new ArrayList<>(merged.values());
    }

    private SaleTicket findTicketOrThrow(UUID ticketId) {
        return saleTicketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy phiếu bán: " + ticketId));
    }

    private void assertTicketOpen(SaleTicket ticket) {
        if (ticket.getStatus() != SaleTicketStatus.OPEN) {
            throw new BadRequestException(
                    "Chỉ được chỉnh sửa khi phiếu OPEN. Status hiện tại: " + ticket.getStatus());
        }
    }

    private String generateUniqueTicketCode() {
        for (int attempt = 0; attempt < 3; attempt++) {
            String code = "SL-"
                    + ZonedDateTime.now(ZoneOffset.UTC).format(CODE_TIME)
                    + "-"
                    + randomSuffix(4);
            if (!saleTicketRepository.existsByTicketCode(code)) {
                return code;
            }
        }
        return "SL-"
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

    private static List<UUID> dedupePreserveOrder(List<UUID> ids) {
        if (ids == null) {
            return List.of();
        }
        Set<UUID> seen = new LinkedHashSet<>();
        for (UUID id : ids) {
            if (id != null) {
                seen.add(id);
            }
        }
        return new ArrayList<>(seen);
    }

    private SaleTicketResponse toResponse(
            SaleTicket ticket, List<SaleTicketItemResponse> items, long itemCount) {
        return SaleTicketResponse.builder()
                .id(ticket.getId())
                .ticketCode(ticket.getTicketCode())
                .title(ticket.getTitle())
                .buyer(ticket.getBuyer())
                .soldAt(ticket.getSoldAt())
                .totalSalePrice(ticket.getTotalSalePrice())
                .notes(ticket.getNotes())
                .status(ticket.getStatus())
                .createdBy(ticket.getCreatedBy())
                .createdAt(ticket.getCreatedAt())
                .updatedAt(ticket.getUpdatedAt())
                .completedAt(ticket.getCompletedAt())
                .itemCount(itemCount)
                .items(items)
                .build();
    }

    private List<SaleTicketItemResponse> toItemResponses(List<SaleTicketItem> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        Set<UUID> equipmentIds = items.stream().map(SaleTicketItem::getEquipmentId).collect(Collectors.toSet());
        List<Equipment> equipments = equipmentRepository.findAllById(equipmentIds);
        Map<UUID, Equipment> equipmentById = equipments.stream()
                .collect(Collectors.toMap(Equipment::getId, Function.identity()));
        Map<UUID, String> equipmentNames = equipments.stream()
                .collect(Collectors.toMap(Equipment::getId, Equipment::getName));

        Set<UUID> skuIds = items.stream()
                .map(SaleTicketItem::getSkuId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        Map<UUID, SkuStatus> skuStatusById = skuIds.isEmpty()
                ? Map.of()
                : equipmentSkuRepository.findAllById(skuIds).stream()
                        .collect(Collectors.toMap(EquipmentSku::getId, EquipmentSku::getStatus));

        return items.stream()
                .map(item -> {
                    Equipment equipment = equipmentById.get(item.getEquipmentId());
                    return SaleTicketItemResponse.builder()
                            .id(item.getId())
                            .ticketId(item.getTicketId())
                            .equipmentId(item.getEquipmentId())
                            .equipmentName(equipmentNames.get(item.getEquipmentId()))
                            .managementType(item.getManagementType())
                            .skuId(item.getSkuId())
                            .skuCode(item.getSkuCode())
                            .quantity(item.getQuantity())
                            .lineSalePrice(item.getLineSalePrice())
                            .skuStatus(item.getSkuId() != null
                                    ? skuStatusById.get(item.getSkuId())
                                    : null)
                            .equipmentForSaleQuantity(
                                    equipment != null
                                            && item.getManagementType() == ManagementType.BY_QUANTITY
                                            ? equipment.getForSaleQuantity()
                                            : null)
                            .createdAt(item.getCreatedAt())
                            .build();
                })
                .toList();
    }

    private EligibleSaleItemResponse toEligibleSerialResponse(EquipmentSku sku) {
        Equipment equipment = sku.getEquipment();
        return EligibleSaleItemResponse.builder()
                .managementType(ManagementType.BY_SERIAL)
                .equipmentId(equipment.getId())
                .equipmentName(equipment.getName())
                .skuId(sku.getId())
                .skuCode(sku.getSkuCode())
                .status(sku.getStatus())
                .build();
    }

    private EligibleSaleItemResponse toEligibleQuantityResponse(Equipment equipment) {
        return EligibleSaleItemResponse.builder()
                .managementType(ManagementType.BY_QUANTITY)
                .equipmentId(equipment.getId())
                .equipmentName(equipment.getName())
                .totalQuantity(equipment.getTotalQuantity())
                .availableQuantity(equipment.getAvailableQuantity())
                .forSaleQuantity(equipment.getForSaleQuantity())
                .maxQuantity(equipment.getForSaleQuantity())
                .build();
    }

    /** SSE-only — admin pages refetch ticket list/detail without persisting in-app notification. */
    private void notifySaleTicketUpdated(UUID ticketId) {
        sseNotificationService.sendToAllAdmins(
                "SALE_TICKET_UPDATED",
                Map.of("ticketId", ticketId.toString()));
    }
}
