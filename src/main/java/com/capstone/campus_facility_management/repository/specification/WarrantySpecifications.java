package com.capstone.campus_facility_management.repository.specification;

import com.capstone.campus_facility_management.common.enums.WarrantyStatus;
import com.capstone.campus_facility_management.dto.request.WarrantyFilter;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.ImportBatch;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.CriteriaBuilder;
import org.springframework.data.jpa.domain.Specification;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class WarrantySpecifications {

    private WarrantySpecifications() {
    }

    public static Specification<ImportBatch> forBatches(
            WarrantyFilter filter,
            OffsetDateTime now,
            OffsetDateTime warningThreshold) {
        return (root, query, cb) -> {
            if (!Long.class.equals(query.getResultType()) && !long.class.equals(query.getResultType())) {
                var equipmentFetch = root.fetch("equipment", JoinType.LEFT);
                equipmentFetch.fetch("category", JoinType.LEFT);
                equipmentFetch.fetch("brand", JoinType.LEFT);
            }

            List<Predicate> predicates = new ArrayList<>();
            var equipment = root.get("equipment");
            predicates.add(cb.isNull(equipment.get("deletedAt")));

            if (filter.getEquipmentId() != null) {
                predicates.add(cb.equal(equipment.get("id"), filter.getEquipmentId()));
            }
            if (filter.getCategoryId() != null) {
                predicates.add(cb.equal(equipment.get("category").get("id"), filter.getCategoryId()));
            }
            if (filter.getBrandId() != null) {
                predicates.add(cb.equal(equipment.get("brand").get("id"), filter.getBrandId()));
            }
            if (filter.getManagementType() != null) {
                predicates.add(cb.equal(equipment.get("managementType"), filter.getManagementType()));
            }
            if (filter.getBatchId() != null) {
                predicates.add(cb.equal(root.get("id"), filter.getBatchId()));
            }
            if (filter.getWarrantyFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(
                        root.get("warrantyExpiresAt"), filter.getWarrantyFrom()));
            }
            if (filter.getWarrantyTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(
                        root.get("warrantyExpiresAt"), filter.getWarrantyTo()));
            }
            if (filter.getStatus() != null) {
                predicates.add(warrantyStatusPredicate(
                        cb, root.get("warrantyExpiresAt"), filter.getStatus(), now, warningThreshold));
            }
            if (hasText(filter.getSupplier())) {
                predicates.add(cb.like(
                        cb.lower(root.get("supplier")), contains(filter.getSupplier())));
            }
            if (hasText(filter.getKeyword())) {
                String keyword = contains(filter.getKeyword());
                predicates.add(cb.or(
                        cb.like(cb.lower(equipment.get("name")), keyword),
                        cb.like(cb.lower(root.get("batchCode")), keyword),
                        cb.like(cb.lower(root.get("supplier")), keyword),
                        cb.like(cb.lower(root.get("contractNumber")), keyword)
                ));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<EquipmentSku> forSkus(
            WarrantyFilter filter,
            OffsetDateTime now,
            OffsetDateTime warningThreshold) {
        return (root, query, cb) -> {
            if (!Long.class.equals(query.getResultType()) && !long.class.equals(query.getResultType())) {
                var equipmentFetch = root.fetch("equipment", JoinType.LEFT);
                equipmentFetch.fetch("category", JoinType.LEFT);
                equipmentFetch.fetch("brand", JoinType.LEFT);
                root.fetch("batch", JoinType.LEFT);
            }

            List<Predicate> predicates = new ArrayList<>();
            var equipment = root.get("equipment");
            Join<EquipmentSku, ImportBatch> batch = root.join("batch", JoinType.LEFT);
            predicates.add(cb.isNull(equipment.get("deletedAt")));

            if (filter.getEquipmentId() != null) {
                predicates.add(cb.equal(equipment.get("id"), filter.getEquipmentId()));
            }
            if (filter.getCategoryId() != null) {
                predicates.add(cb.equal(equipment.get("category").get("id"), filter.getCategoryId()));
            }
            if (filter.getBrandId() != null) {
                predicates.add(cb.equal(equipment.get("brand").get("id"), filter.getBrandId()));
            }
            if (filter.getManagementType() != null) {
                predicates.add(cb.equal(equipment.get("managementType"), filter.getManagementType()));
            }
            if (filter.getBatchId() != null) {
                predicates.add(cb.equal(batch.get("id"), filter.getBatchId()));
            }
            if (filter.getWarrantyFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(
                        root.get("warrantyExpiresAt"), filter.getWarrantyFrom()));
            }
            if (filter.getWarrantyTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(
                        root.get("warrantyExpiresAt"), filter.getWarrantyTo()));
            }
            if (filter.getStatus() != null) {
                predicates.add(warrantyStatusPredicate(
                        cb, root.get("warrantyExpiresAt"), filter.getStatus(), now, warningThreshold));
            }
            if (hasText(filter.getSupplier())) {
                predicates.add(cb.like(
                        cb.lower(batch.get("supplier")), contains(filter.getSupplier())));
            }
            if (hasText(filter.getKeyword())) {
                String keyword = contains(filter.getKeyword());
                predicates.add(cb.or(
                        cb.like(cb.lower(equipment.get("name")), keyword),
                        cb.like(cb.lower(root.get("skuCode")), keyword),
                        cb.like(cb.lower(batch.get("batchCode")), keyword),
                        cb.like(cb.lower(batch.get("supplier")), keyword),
                        cb.like(cb.lower(batch.get("contractNumber")), keyword)
                ));
            }

            query.distinct(true);
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static Predicate warrantyStatusPredicate(
            CriteriaBuilder cb,
            Path<OffsetDateTime> warrantyExpiresAt,
            WarrantyStatus status,
            OffsetDateTime now,
            OffsetDateTime warningThreshold) {
        return switch (status) {
            case UNCONFIGURED -> cb.isNull(warrantyExpiresAt);
            case EXPIRED -> cb.lessThan(warrantyExpiresAt, now);
            case EXPIRING_SOON -> cb.and(
                    cb.greaterThanOrEqualTo(warrantyExpiresAt, now),
                    cb.lessThanOrEqualTo(warrantyExpiresAt, warningThreshold));
            case ACTIVE -> cb.greaterThan(warrantyExpiresAt, warningThreshold);
        };
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String contains(String value) {
        return "%" + value.trim().toLowerCase(Locale.ROOT) + "%";
    }
}
