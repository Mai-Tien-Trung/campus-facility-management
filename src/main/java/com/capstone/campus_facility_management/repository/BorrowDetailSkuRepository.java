package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.dto.response.SkuBorrowContextRow;
import com.capstone.campus_facility_management.entity.BorrowDetailSku;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface BorrowDetailSkuRepository extends JpaRepository<BorrowDetailSku, UUID>,
        JpaSpecificationExecutor<BorrowDetailSku> {

    /**
     * Có reservation confirmed khác (không chồng khung giờ) đang giữ cùng SKU hay không.
     * Dùng khi release: chỉ revert RESERVED → AVAILABLE nếu không còn reservation khác.
     */
    @Query("""
            SELECT COUNT(ds) > 0 FROM BorrowDetailSku ds
            JOIN ds.borrowRequestDetail d
            JOIN d.borrowRequest r
            WHERE ds.equipmentSku.id = :skuId
              AND d.id <> :excludeDetailId
              AND d.confirmedByAdmin = true
              AND d.disapprovedByAdmin = false
              AND r.status IN (
                  com.capstone.campus_facility_management.common.enums.BorrowStatus.PENDING,
                  com.capstone.campus_facility_management.common.enums.BorrowStatus.APPROVED,
                  com.capstone.campus_facility_management.common.enums.BorrowStatus.BORROWED,
                  com.capstone.campus_facility_management.common.enums.BorrowStatus.OVERDUE,
                  com.capstone.campus_facility_management.common.enums.BorrowStatus.RETURNING
              )
            """)
    boolean existsOtherActiveConfirmedReservation(
            @Param("skuId") UUID skuId,
            @Param("excludeDetailId") UUID excludeDetailId
    );

    /**
     * Borrow assignments for SKU lifecycle enrichment — all borrow_items rows for given SKU ids.
     */
    @Query("""
            SELECT new com.capstone.campus_facility_management.dto.response.SkuBorrowContextRow(
                sku.id,
                r.id,
                r.status,
                r.eventPurpose,
                r.createdAt,
                r.expectedBorrowDate,
                u.fullName,
                u.email,
                ds.createdAt,
                ds.updatedAt,
                d.handoverConfirmedByAdmin,
                ds.returnSubmittedAt,
                ds.returnCondition,
                ds.lecturerReturnCondition,
                ds.returnConfirmedByAdmin
            )
            FROM BorrowDetailSku ds
            JOIN ds.equipmentSku sku
            JOIN ds.borrowRequestDetail d
            JOIN d.borrowRequest r
            JOIN User u ON u.id = r.requesterId
            WHERE sku.id IN :skuIds
            ORDER BY sku.id ASC, r.createdAt ASC
            """)
    List<SkuBorrowContextRow> findBorrowContextRowsBySkuIds(@Param("skuIds") Collection<UUID> skuIds);

    /**
     * Liên kết hiện tại giữa một SKU đã ra khỏi kho và người đang giữ nó.
     * Chỉ lấy dòng đã bàn giao, chưa trả và thuộc đơn còn hiệu lực; không lấy lịch sử cũ.
     */
    @Query("""
            SELECT ds FROM BorrowDetailSku ds
            JOIN FETCH ds.equipmentSku sku
            JOIN FETCH sku.equipment e
            JOIN FETCH ds.borrowRequestDetail d
            JOIN FETCH d.borrowRequest r
            WHERE sku.id IN :skuIds
              AND sku.status = com.capstone.campus_facility_management.common.enums.SkuStatus.BORROWED
              AND r.status IN :statuses
              AND d.confirmedByAdmin = true
              AND d.disapprovedByAdmin = false
              AND d.handoverConfirmedByAdmin = true
              AND d.returnConfirmedByAdmin = false
              AND ds.returnConfirmedByAdmin = false
            ORDER BY sku.id ASC, r.createdAt DESC
            """)
    List<BorrowDetailSku> findActiveBorrowedAssignmentsBySkuIds(
            @Param("skuIds") Collection<UUID> skuIds,
            @Param("statuses") Collection<BorrowStatus> statuses
    );
}
