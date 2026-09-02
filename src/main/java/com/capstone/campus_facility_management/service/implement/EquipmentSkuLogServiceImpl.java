package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.common.enums.SkuLogSource;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.response.SkuBorrowContextRow;
import com.capstone.campus_facility_management.dto.response.SkuLogResponse;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.EquipmentSkuLog;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.BorrowDetailSkuRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuLogRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.EquipmentSkuLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class EquipmentSkuLogServiceImpl implements EquipmentSkuLogService {

    private static final Duration LOG_DEDUP_WINDOW = Duration.ofMinutes(10);

    private static final Pattern UUID_IN_NOTES = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"
    );

    private final EquipmentSkuLogRepository skuLogRepository;
    private final EquipmentSkuRepository    skuRepository;
    private final EquipmentRepository       equipmentRepository;
    private final UserRepository            userRepository;
    private final BorrowDetailSkuRepository borrowDetailSkuRepository;

    private static final Set<SkuLogSource> BORROW_SOURCES = EnumSet.of(
            SkuLogSource.BORROW_LOCK,
            SkuLogSource.BORROW_APPROVE,
            SkuLogSource.BORROW_RETURN,
            SkuLogSource.BORROW_DAMAGED,
            SkuLogSource.BORROW_CANCEL,
            SkuLogSource.BORROW_RETURN_SUBMITTED
    );

    private static final Set<SkuLogSource> RETURN_SOURCES = EnumSet.of(
            SkuLogSource.BORROW_RETURN,
            SkuLogSource.BORROW_DAMAGED
    );

    /** Khởi tạo → đặt giữ → … → thanh lý. Dùng khi cùng thời điểm. */
    private static final Map<SkuLogSource, Integer> LIFECYCLE_RANK = lifecycleRank();

    private static Map<SkuLogSource, Integer> lifecycleRank() {
        Map<SkuLogSource, Integer> rank = new EnumMap<>(SkuLogSource.class);
        int i = 0;
        rank.put(SkuLogSource.STOCK_IMPORT, i++);
        rank.put(SkuLogSource.ADMIN_STATUS_UPDATE, i++);
        rank.put(SkuLogSource.BORROW_LOCK, i++);
        rank.put(SkuLogSource.BORROW_APPROVE, i++);
        rank.put(SkuLogSource.ASSET_HANDOVER, i++);
        rank.put(SkuLogSource.BORROW_RETURN_SUBMITTED, i++);
        rank.put(SkuLogSource.BORROW_RETURN, i++);
        rank.put(SkuLogSource.BORROW_DAMAGED, i++);
        rank.put(SkuLogSource.BORROW_CANCEL, i++);
        rank.put(SkuLogSource.AUDIT_LOST, i++);
        rank.put(SkuLogSource.REPAIR_STARTED, i++);
        rank.put(SkuLogSource.REPAIR_RESOLVED, i++);
        rank.put(SkuLogSource.REPAIR_UNREPAIRABLE, i++);
        rank.put(SkuLogSource.LIQUIDATION_SOLD, i++);
        rank.put(SkuLogSource.AUTO_DISPOSED, i);
        return Map.copyOf(rank);
    }

    private static void sortLifecycleAscending(List<SkuLogResponse> logs) {
        logs.sort(Comparator
                .comparing(SkuLogResponse::getCreatedAt)
                .thenComparingInt(log -> LIFECYCLE_RANK.getOrDefault(log.getSource(), 99)));
    }

    @Override
    @Transactional
    public void logStatusChange(EquipmentSku sku,
                                SkuStatus from,
                                SkuStatus to,
                                UUID changedBy,
                                SkuLogSource source,
                                String notes) {
        EquipmentSkuLog entry = EquipmentSkuLog.builder()
                .sku(sku)
                .fromStatus(from)
                .toStatus(to)
                .changedBy(changedBy)
                .source(source)
                .notes(notes)
                .build();

        skuLogRepository.save(entry);
        log.debug("SKU log: [{}] {} → {} ({})", sku.getSkuCode(), from, to, source);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SkuLogResponse> getLogsBySku(UUID skuId) {
        EquipmentSku sku = skuRepository.findByIdWithActiveEquipment(skuId)
                .orElseThrow(() -> new ResourceNotFoundException("SKU not found: " + skuId));

        List<EquipmentSkuLog> logs = skuLogRepository.findBySkuId(skuId);
        Map<UUID, List<SkuBorrowContextRow>> contextsBySku = loadBorrowContexts(List.of(skuId));
        List<SkuBorrowContextRow> contexts = contextsBySku.getOrDefault(skuId, List.of());

        return buildMergedTimeline(sku.getId(), sku.getSkuCode(), logs, contexts);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SkuLogResponse> getLogsByEquipment(UUID equipmentId) {
        equipmentRepository.findById(equipmentId)
                .filter(e -> e.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment not found: " + equipmentId));

        List<EquipmentSku> skus = skuRepository.findByEquipmentIdAndStatus(equipmentId, null);
        List<EquipmentSkuLog> logs = skuLogRepository.findByEquipmentId(equipmentId);

        Map<UUID, String> skuCodes = new LinkedHashMap<>();
        for (EquipmentSku sku : skus) {
            skuCodes.put(sku.getId(), sku.getSkuCode());
        }
        for (EquipmentSkuLog log : logs) {
            skuCodes.putIfAbsent(log.getSku().getId(), log.getSku().getSkuCode());
        }

        List<UUID> skuIds = List.copyOf(skuCodes.keySet());
        Map<UUID, List<SkuBorrowContextRow>> contextsBySku = loadBorrowContexts(skuIds);
        Map<UUID, List<EquipmentSkuLog>> logsBySku = logs.stream()
                .collect(Collectors.groupingBy(l -> l.getSku().getId()));

        List<SkuLogResponse> merged = new ArrayList<>();
        for (Map.Entry<UUID, String> entry : skuCodes.entrySet()) {
            UUID skuId = entry.getKey();
            merged.addAll(buildMergedTimeline(
                    skuId,
                    entry.getValue(),
                    logsBySku.getOrDefault(skuId, List.of()),
                    contextsBySku.getOrDefault(skuId, List.of())));
        }

        sortLifecycleAscending(merged);
        return merged;
    }

    private List<SkuLogResponse> buildMergedTimeline(UUID skuId,
                                                     String skuCode,
                                                     List<EquipmentSkuLog> logs,
                                                     List<SkuBorrowContextRow> contexts) {
        List<SkuLogResponse> persisted = logs.stream()
                .map(log -> toResponse(log, contexts))
                .toList();

        List<SkuLogResponse> synthetic = buildSyntheticBorrowEvents(skuId, skuCode, persisted, contexts);

        List<SkuLogResponse> merged = new ArrayList<>(persisted.size() + synthetic.size());
        merged.addAll(persisted);
        merged.addAll(synthetic);
        sortLifecycleAscending(merged);
        return merged;
    }

    private List<SkuLogResponse> buildSyntheticBorrowEvents(UUID skuId,
                                                            String skuCode,
                                                            List<SkuLogResponse> persisted,
                                                            List<SkuBorrowContextRow> contexts) {
        List<SkuLogResponse> synthetic = new ArrayList<>();

        for (SkuBorrowContextRow ctx : contexts) {
            // Bàn giao / gán serial vào đơn mượn
            if (ctx.isHandoverConfirmedByAdmin()) {
                OffsetDateTime handoverAt = ctx.getExpectedBorrowDate() != null
                        ? ctx.getExpectedBorrowDate()
                        : ctx.getAssignmentCreatedAt();
                if (!hasNearbyLog(persisted, SkuLogSource.BORROW_APPROVE, handoverAt)) {
                    synthetic.add(buildSyntheticEvent(
                            skuId, skuCode, ctx, SkuLogSource.BORROW_APPROVE,
                            SkuStatus.RESERVED, SkuStatus.BORROWED, handoverAt,
                            null,
                            "Bàn giao thiết bị cho người mượn (từ hồ sơ đơn mượn)"));
                }
            }

            // Người mượn nộp trả (đang chờ admin)
            if (ctx.getReturnSubmittedAt() != null && !ctx.isReturnConfirmedByAdmin()) {
                OffsetDateTime submittedAt = ctx.getReturnSubmittedAt();
                if (!hasNearbyLog(persisted, SkuLogSource.BORROW_RETURN_SUBMITTED, submittedAt)) {
                    ItemCondition reported = ctx.getLecturerReturnCondition() != null
                            ? ctx.getLecturerReturnCondition()
                            : ctx.getReturnCondition();
                    synthetic.add(buildSyntheticEvent(
                            skuId, skuCode, ctx, SkuLogSource.BORROW_RETURN_SUBMITTED,
                            SkuStatus.BORROWED, SkuStatus.BORROWED, submittedAt,
                            reported,
                            "Người mượn nộp trả thiết bị (chờ admin xác nhận)"));
                }
            }

            // Admin đã xác nhận trả
            if (ctx.isReturnConfirmedByAdmin()) {
                OffsetDateTime confirmedAt = ctx.getAssignmentUpdatedAt();
                ItemCondition cond = ctx.getReturnCondition() != null
                        ? ctx.getReturnCondition()
                        : ctx.getLecturerReturnCondition();
                SkuLogSource source = isDamagedOrLost(cond)
                        ? SkuLogSource.BORROW_DAMAGED
                        : SkuLogSource.BORROW_RETURN;
                SkuStatus toStatus = resolveReturnTargetStatus(cond);

                if (!hasNearbyLog(persisted, source, confirmedAt)) {
                    synthetic.add(buildSyntheticEvent(
                            skuId, skuCode, ctx, source,
                            SkuStatus.BORROWED, toStatus, confirmedAt,
                            cond,
                            "Admin xác nhận trả thiết bị (từ hồ sơ đơn mượn)"));
                }
            }
        }

        return synthetic;
    }

    private SkuLogResponse buildSyntheticEvent(UUID skuId,
                                               String skuCode,
                                               SkuBorrowContextRow ctx,
                                               SkuLogSource source,
                                               SkuStatus fromStatus,
                                               SkuStatus toStatus,
                                               OffsetDateTime at,
                                               ItemCondition returnCondition,
                                               String notes) {
        String returnConfirmedByName = RETURN_SOURCES.contains(source) ? null : null;
        if (RETURN_SOURCES.contains(source)) {
            // Synthetic confirm — admin name unknown historically
            returnConfirmedByName = null;
        }

        boolean submittedByBorrower = source == SkuLogSource.BORROW_RETURN_SUBMITTED;

        return SkuLogResponse.builder()
                .id(deriveSyntheticId(skuId, ctx.getBorrowRequestId(), source, at))
                .skuId(skuId)
                .skuCode(skuCode)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .source(source)
                .changedByName(submittedByBorrower ? ctx.getBorrowerName() : null)
                .changedByEmail(submittedByBorrower ? ctx.getBorrowerEmail() : null)
                .borrowerName(ctx.getBorrowerName())
                .borrowerEmail(ctx.getBorrowerEmail())
                .borrowRequestId(ctx.getBorrowRequestId())
                .fromBorrowRequestId(ctx.getBorrowRequestId())
                .fromBorrowerName(ctx.getBorrowerName())
                .fromBorrowerEmail(ctx.getBorrowerEmail())
                .borrowRequestStatus(ctx.getBorrowRequestStatus())
                .borrowEventPurpose(ctx.getEventPurpose())
                .returnCondition(returnCondition)
                .returnConfirmedByName(returnConfirmedByName)
                .notes(notes)
                .createdAt(at)
                .derivedFromBorrowRecord(true)
                .build();
    }

    private static UUID deriveSyntheticId(UUID skuId,
                                          UUID borrowRequestId,
                                          SkuLogSource source,
                                          OffsetDateTime at) {
        String seed = "sku-borrow-" + skuId + "-" + borrowRequestId + "-" + source + "-" + at.toInstant();
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8));
    }

    private static SkuStatus resolveReturnTargetStatus(ItemCondition cond) {
        if (cond == ItemCondition.DAMAGED) {
            return SkuStatus.DAMAGED;
        }
        if (cond == ItemCondition.LOST) {
            return SkuStatus.LOST;
        }
        return SkuStatus.AVAILABLE;
    }

    private static boolean isDamagedOrLost(ItemCondition cond) {
        return cond == ItemCondition.DAMAGED || cond == ItemCondition.LOST;
    }

    private boolean hasNearbyLog(List<SkuLogResponse> logs,
                                 SkuLogSource source,
                                 OffsetDateTime at) {
        if (at == null) {
            return false;
        }
        return logs.stream().anyMatch(l ->
                l.getSource() == source
                        && Duration.between(l.getCreatedAt(), at).abs().compareTo(LOG_DEDUP_WINDOW) <= 0);
    }

    private Map<UUID, List<SkuBorrowContextRow>> loadBorrowContexts(List<UUID> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return Map.of();
        }
        return borrowDetailSkuRepository.findBorrowContextRowsBySkuIds(skuIds).stream()
                .collect(Collectors.groupingBy(SkuBorrowContextRow::getSkuId));
    }

    private SkuLogResponse toResponse(EquipmentSkuLog log, List<SkuBorrowContextRow> borrowContexts) {
        User actor = log.getChangedBy() != null
                ? userRepository.findById(log.getChangedBy()).orElse(null)
                : null;
        String changedByName = actor != null ? actor.getFullName() : null;
        String changedByEmail = actor != null ? actor.getEmail() : null;

        SkuBorrowContextRow borrowContext = resolveBorrowContext(log, borrowContexts);
        HandoverParties parties = resolveHandoverParties(log, borrowContexts, borrowContext);

        ItemCondition returnCondition = null;
        if (borrowContext != null && isReturnRelated(log.getSource())) {
            returnCondition = borrowContext.getReturnCondition() != null
                    ? borrowContext.getReturnCondition()
                    : borrowContext.getLecturerReturnCondition();
        }

        String returnConfirmedByName = null;
        if (RETURN_SOURCES.contains(log.getSource()) && changedByName != null) {
            returnConfirmedByName = changedByName;
        }

        return SkuLogResponse.builder()
                .id(log.getId())
                .skuId(log.getSku().getId())
                .skuCode(log.getSku().getSkuCode())
                .fromStatus(log.getFromStatus())
                .toStatus(log.getToStatus())
                .source(log.getSource())
                .changedByName(changedByName)
                .changedByEmail(changedByEmail)
                .borrowerName(borrowContext != null ? borrowContext.getBorrowerName() : null)
                .borrowerEmail(borrowContext != null ? borrowContext.getBorrowerEmail() : null)
                .borrowRequestId(borrowContext != null ? borrowContext.getBorrowRequestId() : null)
                .fromBorrowRequestId(parties.fromRequestId())
                .fromBorrowerName(parties.fromName())
                .fromBorrowerEmail(parties.fromEmail())
                .toBorrowRequestId(parties.toRequestId())
                .toBorrowerName(parties.toName())
                .toBorrowerEmail(parties.toEmail())
                .borrowRequestStatus(borrowContext != null ? borrowContext.getBorrowRequestStatus() : null)
                .borrowEventPurpose(borrowContext != null ? borrowContext.getEventPurpose() : null)
                .returnCondition(returnCondition)
                .returnConfirmedByName(returnConfirmedByName)
                .notes(log.getNotes())
                .createdAt(log.getCreatedAt())
                .derivedFromBorrowRecord(false)
                .build();
    }

    private record HandoverParties(
            UUID fromRequestId,
            String fromName,
            String fromEmail,
            UUID toRequestId,
            String toName,
            String toEmail
    ) {}

    private HandoverParties resolveHandoverParties(EquipmentSkuLog log,
                                                   List<SkuBorrowContextRow> contexts,
                                                   SkuBorrowContextRow primary) {
        UUID fromId = null;
        UUID toId = null;
        if (log.getSource() == SkuLogSource.ASSET_HANDOVER) {
            List<UUID> ids = parseUuidsFromNotes(log.getNotes());
            if (!ids.isEmpty()) {
                fromId = ids.getFirst();
            }
            if (ids.size() >= 2) {
                toId = ids.get(1);
            }
        }
        if (fromId == null && primary != null) {
            fromId = primary.getBorrowRequestId();
        }

        SkuBorrowContextRow from = findContextByRequestId(contexts, fromId);
        SkuBorrowContextRow to = findContextByRequestId(contexts, toId);
        if (from == null) {
            from = primary;
        }

        return new HandoverParties(
                from != null ? from.getBorrowRequestId() : fromId,
                from != null ? from.getBorrowerName() : null,
                from != null ? from.getBorrowerEmail() : null,
                to != null ? to.getBorrowRequestId() : toId,
                to != null ? to.getBorrowerName() : null,
                to != null ? to.getBorrowerEmail() : null
        );
    }

    private static SkuBorrowContextRow findContextByRequestId(List<SkuBorrowContextRow> contexts, UUID requestId) {
        if (requestId == null || contexts == null || contexts.isEmpty()) {
            return null;
        }
        return contexts.stream()
                .filter(c -> requestId.equals(c.getBorrowRequestId()))
                .findFirst()
                .orElse(null);
    }

    private boolean isReturnRelated(SkuLogSource source) {
        return RETURN_SOURCES.contains(source)
                || source == SkuLogSource.BORROW_RETURN_SUBMITTED
                || source == SkuLogSource.ASSET_HANDOVER;
    }

    private SkuBorrowContextRow resolveBorrowContext(EquipmentSkuLog log,
                                                     List<SkuBorrowContextRow> contexts) {
        if (contexts.isEmpty()) {
            return null;
        }

        OffsetDateTime t = log.getCreatedAt();
        SkuLogSource source = log.getSource();

        if (source == SkuLogSource.ASSET_HANDOVER && log.getNotes() != null) {
            UUID parsed = parseFirstUuidFromNotes(log.getNotes());
            if (parsed != null) {
                Optional<SkuBorrowContextRow> byNotes = contexts.stream()
                        .filter(c -> parsed.equals(c.getBorrowRequestId()))
                        .findFirst();
                if (byNotes.isPresent()) {
                    return byNotes.get();
                }
            }
        }

        if (source == SkuLogSource.REPAIR_STARTED
                || source == SkuLogSource.REPAIR_RESOLVED
                || source == SkuLogSource.REPAIR_UNREPAIRABLE) {
            Optional<SkuBorrowContextRow> fromDamagedReturn = contexts.stream()
                    .filter(SkuBorrowContextRow::isReturnConfirmedByAdmin)
                    .filter(c -> isDamagedOrLost(c.getReturnCondition())
                            || isDamagedOrLost(c.getLecturerReturnCondition()))
                    .filter(c -> c.getAssignmentUpdatedAt().isBefore(t.plusHours(1)))
                    .max(Comparator.comparing(SkuBorrowContextRow::getAssignmentUpdatedAt));
            if (fromDamagedReturn.isPresent()) {
                return fromDamagedReturn.get();
            }
        }

        if (!BORROW_SOURCES.contains(source)
                && source != SkuLogSource.ASSET_HANDOVER
                && source != SkuLogSource.REPAIR_STARTED
                && source != SkuLogSource.REPAIR_RESOLVED
                && source != SkuLogSource.REPAIR_UNREPAIRABLE) {
            return null;
        }

        if (RETURN_SOURCES.contains(source)) {
            Optional<SkuBorrowContextRow> byReturn = contexts.stream()
                    .filter(SkuBorrowContextRow::isReturnConfirmedByAdmin)
                    .filter(c -> Duration.between(c.getAssignmentUpdatedAt(), t).abs().toHours() <= 72)
                    .min(Comparator.comparing(c ->
                            Duration.between(c.getAssignmentUpdatedAt(), t).abs()));
            if (byReturn.isPresent()) {
                return byReturn.get();
            }
        }

        Optional<SkuBorrowContextRow> activeAtTime = contexts.stream()
                .filter(c -> !c.getAssignmentCreatedAt().isAfter(t.plusMinutes(5)))
                .max(Comparator.comparing(SkuBorrowContextRow::getBorrowRequestCreatedAt));
        if (activeAtTime.isPresent()) {
            return activeAtTime.get();
        }

        return contexts.stream()
                .filter(c -> {
                    OffsetDateTime created = c.getBorrowRequestCreatedAt();
                    return !created.isBefore(t.minusDays(1)) && !created.isAfter(t.plusDays(7));
                })
                .min(Comparator.comparing(c ->
                        Duration.between(t, c.getBorrowRequestCreatedAt()).abs()))
                .orElse(null);
    }

    private List<UUID> parseUuidsFromNotes(String notes) {
        List<UUID> ids = new ArrayList<>();
        if (notes == null || notes.isBlank()) {
            return ids;
        }
        Matcher matcher = UUID_IN_NOTES.matcher(notes);
        while (matcher.find()) {
            try {
                ids.add(UUID.fromString(matcher.group()));
            } catch (IllegalArgumentException ignored) {
                // skip malformed
            }
        }
        return ids;
    }

    private UUID parseFirstUuidFromNotes(String notes) {
        List<UUID> ids = parseUuidsFromNotes(notes);
        return ids.isEmpty() ? null : ids.getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportEquipmentSkuLogsCsv(UUID equipmentId) {
        List<SkuLogResponse> rows = getLogsByEquipment(equipmentId);
        return toCsv(rows);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportSkuLogsCsv(UUID skuId) {
        List<SkuLogResponse> rows = getLogsBySku(skuId);
        return toCsv(rows);
    }

    private byte[] toCsv(List<SkuLogResponse> rows) {
        DateTimeFormatter dtf = DateTimeFormatter
                .ofPattern("dd/MM/yyyy HH:mm")
                .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("Mã SKU,Trạng thái trước,Trạng thái sau,Nguồn thay đổi,Người thực hiện,Email thực hiện,Người mượn,Email mượn,Mã đơn mượn,Sang đơn,Người nhận,Email nhận,Trạng thái đơn,Tình trạng trả,Thời gian,Ghi chú\n");

        for (SkuLogResponse row : rows) {
            UUID fromRequestId = row.getFromBorrowRequestId() != null
                    ? row.getFromBorrowRequestId()
                    : row.getBorrowRequestId();
            String fromName = row.getFromBorrowerName() != null
                    ? row.getFromBorrowerName()
                    : row.getBorrowerName();
            String fromEmail = row.getFromBorrowerEmail() != null
                    ? row.getFromBorrowerEmail()
                    : row.getBorrowerEmail();
            sb.append(String.format("%s,%s,%s,%s,\"%s\",\"%s\",\"%s\",\"%s\",%s,%s,\"%s\",\"%s\",%s,%s,%s,\"%s\"\n",
                    row.getSkuCode(),
                    row.getFromStatus() != null ? row.getFromStatus() : "—",
                    row.getToStatus(),
                    row.getSource(),
                    csvEscape(row.getChangedByName()),
                    csvEscape(row.getChangedByEmail()),
                    csvEscape(fromName),
                    csvEscape(fromEmail),
                    fromRequestId != null ? fromRequestId : "",
                    row.getToBorrowRequestId() != null ? row.getToBorrowRequestId() : "",
                    csvEscape(row.getToBorrowerName()),
                    csvEscape(row.getToBorrowerEmail()),
                    row.getBorrowRequestStatus() != null ? row.getBorrowRequestStatus() : "",
                    row.getReturnCondition() != null ? row.getReturnCondition() : "",
                    dtf.format(row.getCreatedAt()),
                    csvEscape(row.getNotes())
            ));
        }

        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String csvEscape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\"", "\"\"");
    }
}
