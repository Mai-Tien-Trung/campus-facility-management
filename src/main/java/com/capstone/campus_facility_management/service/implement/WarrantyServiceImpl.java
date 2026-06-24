package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.WarrantyViewMode;
import com.capstone.campus_facility_management.dto.request.WarrantyFilter;
import com.capstone.campus_facility_management.dto.response.WarrantyItemResponse;
import com.capstone.campus_facility_management.dto.response.WarrantySummaryResponse;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.ImportBatch;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.ImportBatchRepository;
import com.capstone.campus_facility_management.repository.projection.WarrantySummaryProjection;
import com.capstone.campus_facility_management.repository.specification.WarrantySpecifications;
import com.capstone.campus_facility_management.service.WarrantyService;
import com.capstone.campus_facility_management.utils.WarrantyStatusResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class WarrantyServiceImpl implements WarrantyService {

    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Set<Integer> ALLOWED_WARNING_DAYS = Set.of(30, 60, 90);
    private static final Set<String> BATCH_SORT_FIELDS = Set.of(
            "warrantyExpiresAt", "warrantyStartedAt", "createdAt", "batchCode", "quantity");
    private static final Set<String> SKU_SORT_FIELDS = Set.of(
            "warrantyExpiresAt", "warrantyStartedAt", "createdAt", "updatedAt", "skuCode");
    private static final DateTimeFormatter CSV_DATE = DateTimeFormatter
            .ofPattern("dd/MM/yyyy")
            .withZone(VIETNAM_ZONE);

    private final EquipmentSkuRepository skuRepository;
    private final ImportBatchRepository importBatchRepository;

    @Override
    @Transactional(readOnly = true)
    public WarrantySummaryResponse getSummary(int expiringWithinDays) {
        validateWarningDays(expiringWithinDays);
        OffsetDateTime now = OffsetDateTime.now(VIETNAM_ZONE);
        OffsetDateTime warningThreshold = now.plusDays(expiringWithinDays);

        WarrantySummaryProjection serial = skuRepository
                .summarizeWarrantyStatuses(now, warningThreshold);
        WarrantySummaryProjection quantity = importBatchRepository
                .summarizeWarrantyStatuses(now, warningThreshold);

        long active = serial.getActive() + quantity.getActive();
        long expiringSoon = serial.getExpiringSoon() + quantity.getExpiringSoon();
        long expired = serial.getExpired() + quantity.getExpired();
        long unconfigured = serial.getUnconfigured() + quantity.getUnconfigured();

        return WarrantySummaryResponse.builder()
                .active(active)
                .expiringSoon(expiringSoon)
                .expired(expired)
                .unconfigured(unconfigured)
                .total(active + expiringSoon + expired + unconfigured)
                .expiringWithinDays(expiringWithinDays)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<WarrantyItemResponse> getWarranties(WarrantyFilter filter, Pageable pageable) {
        validateFilter(filter);
        OffsetDateTime now = OffsetDateTime.now(VIETNAM_ZONE);
        OffsetDateTime warningThreshold = now.plusDays(filter.getExpiringWithinDays());
        Pageable safePageable = sanitizePageable(pageable, filter.getViewMode());

        if (filter.getViewMode() == WarrantyViewMode.SKU) {
            return skuRepository.findAll(
                            WarrantySpecifications.forSkus(filter, now, warningThreshold), safePageable)
                    .map(sku -> toSkuResponse(sku, now, warningThreshold));
        }

        return importBatchRepository.findAll(
                        WarrantySpecifications.forBatches(filter, now, warningThreshold), safePageable)
                .map(batch -> toBatchResponse(batch, now, warningThreshold));
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportWarranties(WarrantyFilter filter) {
        validateFilter(filter);
        OffsetDateTime now = OffsetDateTime.now(VIETNAM_ZONE);
        OffsetDateTime warningThreshold = now.plusDays(filter.getExpiringWithinDays());
        Sort sort = Sort.by(Sort.Direction.ASC, "warrantyExpiresAt");

        List<WarrantyItemResponse> rows;
        if (filter.getViewMode() == WarrantyViewMode.SKU) {
            rows = skuRepository.findAll(
                            WarrantySpecifications.forSkus(filter, now, warningThreshold), sort)
                    .stream()
                    .map(sku -> toSkuResponse(sku, now, warningThreshold))
                    .toList();
        } else {
            rows = importBatchRepository.findAll(
                            WarrantySpecifications.forBatches(filter, now, warningThreshold), sort)
                    .stream()
                    .map(batch -> toBatchResponse(batch, now, warningThreshold))
                    .toList();
        }

        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("Chế độ,Tên thiết bị,Danh mục,Thương hiệu,Loại quản lý,")
                .append("Mã lô,Mã SKU,Trạng thái SKU,Số lượng,")
                .append("Bắt đầu bảo hành,Hết hạn bảo hành,Trạng thái bảo hành,")
                .append("Số ngày còn lại,Nhà cung cấp,Số hợp đồng\n");

        for (WarrantyItemResponse row : rows) {
            csv.append(csv(row.getViewMode().name())).append(',')
                    .append(csv(row.getEquipmentName())).append(',')
                    .append(csv(row.getCategoryName())).append(',')
                    .append(csv(row.getBrandName())).append(',')
                    .append(csv(row.getManagementType() != null ? row.getManagementType().name() : null)).append(',')
                    .append(csv(row.getBatchCode())).append(',')
                    .append(csv(row.getSkuCode())).append(',')
                    .append(csv(row.getSkuStatus() != null ? row.getSkuStatus().name() : null)).append(',')
                    .append(row.getQuantity()).append(',')
                    .append(csv(formatDate(row.getWarrantyStartedAt()))).append(',')
                    .append(csv(formatDate(row.getWarrantyExpiresAt()))).append(',')
                    .append(csv(row.getWarrantyStatus().name())).append(',')
                    .append(row.getRemainingDays() != null ? row.getRemainingDays() : "").append(',')
                    .append(csv(row.getSupplier())).append(',')
                    .append(csv(row.getContractNumber())).append('\n');
        }

        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private WarrantyItemResponse toBatchResponse(
            ImportBatch batch,
            OffsetDateTime now,
            OffsetDateTime warningThreshold) {
        Equipment equipment = batch.getEquipment();
        return WarrantyItemResponse.builder()
                .viewMode(WarrantyViewMode.BATCH)
                .equipmentId(equipment.getId())
                .equipmentName(equipment.getName())
                .equipmentImageUrl(resolveDisplayImageUrl(equipment))
                .categoryId(equipment.getCategory() != null ? equipment.getCategory().getId() : null)
                .categoryName(equipment.getCategory() != null ? equipment.getCategory().getName() : null)
                .brandId(equipment.getBrand() != null ? equipment.getBrand().getId() : null)
                .brandName(equipment.getBrand() != null ? equipment.getBrand().getName() : null)
                .managementType(equipment.getManagementType())
                .batchId(batch.getId())
                .batchCode(batch.getBatchCode())
                .quantity(batch.getQuantity())
                .warrantyStartedAt(batch.getWarrantyStartedAt())
                .warrantyExpiresAt(batch.getWarrantyExpiresAt())
                .warrantyStatus(WarrantyStatusResolver.resolve(
                        batch.getWarrantyExpiresAt(), now, warningThreshold))
                .remainingDays(remainingDays(batch.getWarrantyExpiresAt(), now))
                .supplier(batch.getSupplier())
                .contractNumber(batch.getContractNumber())
                .build();
    }

    private WarrantyItemResponse toSkuResponse(
            EquipmentSku sku,
            OffsetDateTime now,
            OffsetDateTime warningThreshold) {
        Equipment equipment = sku.getEquipment();
        ImportBatch batch = sku.getBatch();
        return WarrantyItemResponse.builder()
                .viewMode(WarrantyViewMode.SKU)
                .equipmentId(equipment.getId())
                .equipmentName(equipment.getName())
                .equipmentImageUrl(resolveDisplayImageUrl(equipment))
                .categoryId(equipment.getCategory() != null ? equipment.getCategory().getId() : null)
                .categoryName(equipment.getCategory() != null ? equipment.getCategory().getName() : null)
                .brandId(equipment.getBrand() != null ? equipment.getBrand().getId() : null)
                .brandName(equipment.getBrand() != null ? equipment.getBrand().getName() : null)
                .managementType(equipment.getManagementType())
                .batchId(batch != null ? batch.getId() : null)
                .batchCode(batch != null ? batch.getBatchCode() : null)
                .skuId(sku.getId())
                .skuCode(sku.getSkuCode())
                .skuStatus(sku.getStatus())
                .quantity(1)
                .warrantyStartedAt(sku.getWarrantyStartedAt())
                .warrantyExpiresAt(sku.getWarrantyExpiresAt())
                .warrantyStatus(WarrantyStatusResolver.resolve(
                        sku.getWarrantyExpiresAt(), now, warningThreshold))
                .remainingDays(remainingDays(sku.getWarrantyExpiresAt(), now))
                .supplier(batch != null ? batch.getSupplier() : null)
                .contractNumber(batch != null ? batch.getContractNumber() : null)
                .build();
    }

    private String resolveDisplayImageUrl(Equipment equipment) {
        if (equipment.getImageUrl() != null && !equipment.getImageUrl().isBlank()) {
            return equipment.getImageUrl().trim();
        }
        if (equipment.getCategory() == null
                || equipment.getCategory().getImageUrl() == null
                || equipment.getCategory().getImageUrl().isBlank()) {
            return null;
        }
        return equipment.getCategory().getImageUrl().trim();
    }

    private Pageable sanitizePageable(Pageable pageable, WarrantyViewMode viewMode) {
        Set<String> allowedFields = viewMode == WarrantyViewMode.SKU
                ? SKU_SORT_FIELDS
                : BATCH_SORT_FIELDS;
        Sort sort = pageable.getSort().isUnsorted()
                ? Sort.by(Sort.Direction.ASC, "warrantyExpiresAt")
                : pageable.getSort();

        for (Sort.Order order : sort) {
            if (!allowedFields.contains(order.getProperty())) {
                throw new BadRequestException(
                        "Unsupported sort field '" + order.getProperty() + "' for " + viewMode + " view.");
            }
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort);
    }

    private void validateFilter(WarrantyFilter filter) {
        if (filter == null || filter.getViewMode() == null) {
            throw new BadRequestException("viewMode is required.");
        }
        validateWarningDays(filter.getExpiringWithinDays());
        if (filter.getWarrantyFrom() != null && filter.getWarrantyTo() != null
                && filter.getWarrantyFrom().isAfter(filter.getWarrantyTo())) {
            throw new BadRequestException("warrantyFrom must not be after warrantyTo.");
        }
    }

    private void validateWarningDays(int expiringWithinDays) {
        if (!ALLOWED_WARNING_DAYS.contains(expiringWithinDays)) {
            throw new BadRequestException("expiringWithinDays must be one of: 30, 60, 90.");
        }
    }

    private Long remainingDays(OffsetDateTime warrantyExpiresAt, OffsetDateTime now) {
        if (warrantyExpiresAt == null) {
            return null;
        }
        LocalDate today = now.atZoneSameInstant(VIETNAM_ZONE).toLocalDate();
        LocalDate expiryDate = warrantyExpiresAt.atZoneSameInstant(VIETNAM_ZONE).toLocalDate();
        return ChronoUnit.DAYS.between(today, expiryDate);
    }

    private String formatDate(OffsetDateTime value) {
        return value == null ? null : CSV_DATE.format(value);
    }

    private String csv(String value) {
        if (value == null) {
            return "";
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }
}
