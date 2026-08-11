package com.capstone.campus_facility_management.scheduler;

import com.capstone.campus_facility_management.common.enums.SkuLogSource;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentAudit;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.repository.EquipmentAuditRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.service.EquipmentSkuLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Component
@RequiredArgsConstructor
public class DamagedEquipmentDisposalScheduler {

    private final EquipmentSkuRepository skuRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentAuditRepository auditRepository;
    private final EquipmentSkuLogService skuLogService;

    @Value("${warehouse.damaged-disposal.enabled:true}")
    private boolean enabled;

    @Value("${warehouse.damaged-disposal.after-days:30}")
    private long afterDays;

    @Value("${warehouse.damaged-disposal.batch-size:200}")
    private int batchSize;

    @Value("${warehouse.damaged-disposal.max-batches:10}")
    private int maxBatches;

    /**
     * Tự loại khỏi tài sản hoạt động các SKU BY_SERIAL bị DAMAGED quá hạn xử lý.
     *
     * <p>Không hard-delete dữ liệu: SKU chuyển sang DISPOSED, totalQuantity giảm,
     * log trạng thái và EquipmentAudit vẫn giữ lịch sử để đối chiếu.</p>
     */
    @Scheduled(
            cron = "${warehouse.damaged-disposal.cron:0 15 2 * * *}",
            zone = "${warehouse.damaged-disposal.zone:Asia/Ho_Chi_Minh}"
    )
    @Transactional
    public void autoDisposeDamagedSkus() {
        if (!enabled) {
            return;
        }

        int processed = 0;
        for (int batchNo = 0; batchNo < Math.max(1, maxBatches); batchNo++) {
            List<EquipmentSku> candidates = skuRepository.findDamagedSkusReadyForDisposal(
                    SkuStatus.DAMAGED,
                    OffsetDateTime.now().minusDays(afterDays),
                    PageRequest.of(0, Math.max(1, batchSize))
            );

            if (candidates.isEmpty()) {
                break;
            }

            processed += disposeBatch(candidates);
            if (candidates.size() < Math.max(1, batchSize)) {
                break;
            }
        }

        if (processed > 0) {
            log.info("Auto-disposed {} DAMAGED SKU(s) older than {} day(s)", processed, afterDays);
        }
    }

    private int disposeBatch(List<EquipmentSku> candidates) {
        Map<UUID, List<EquipmentSku>> byEquipment = candidates.stream()
                .collect(Collectors.groupingBy(
                        sku -> sku.getEquipment().getId(),
                        LinkedHashMap::new,
                        Collectors.toList()));

        int processed = 0;
        OffsetDateTime now = OffsetDateTime.now();

        for (Map.Entry<UUID, List<EquipmentSku>> entry : byEquipment.entrySet()) {
            UUID equipmentId = entry.getKey();
            Equipment equipment = equipmentRepository.findByIdWithLock(equipmentId).orElse(null);
            if (equipment == null) {
                log.warn("Skip auto-dispose for deleted/missing equipment: {}", equipmentId);
                continue;
            }

            int previousQty = equipment.getTotalQuantity();
            int disposedCount = 0;

            for (EquipmentSku sku : entry.getValue()) {
                if (sku.getStatus() != SkuStatus.DAMAGED) {
                    continue;
                }

                sku.setStatus(SkuStatus.DISPOSED);
                if (sku.getDamagedAt() == null) {
                    sku.setDamagedAt(now);
                }
                sku.setDisposedAt(now);
                skuRepository.save(sku);

                skuLogService.logStatusChange(
                        sku,
                        SkuStatus.DAMAGED,
                        SkuStatus.DISPOSED,
                        null,
                        SkuLogSource.AUTO_DISPOSED,
                        "Tự động loại khỏi tài sản hoạt động sau "
                                + afterDays + " ngày ở trạng thái DAMAGED"
                );
                disposedCount++;
            }

            if (disposedCount == 0) {
                continue;
            }

            int newQty = Math.max(0, previousQty - disposedCount);
            equipment.setTotalQuantity(newQty);
            equipment.setAvailableQuantity(Math.min(equipment.getAvailableQuantity(), newQty));
            equipmentRepository.save(equipment);

            auditRepository.save(EquipmentAudit.builder()
                    .equipment(equipment)
                    .previousQty(previousQty)
                    .newQty(newQty)
                    .reason("Tự động loại bỏ " + disposedCount
                            + " thiết bị hỏng quá " + afterDays + " ngày")
                    .createdBy(null)
                    .sessionId(null)
                    .build());

            processed += disposedCount;
            log.info("Auto-disposed {} SKU(s) for equipment {}: total {} -> {}",
                    disposedCount, equipmentId, previousQty, newQty);
        }

        return processed;
    }
}
