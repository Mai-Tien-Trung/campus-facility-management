package com.capstone.campus_facility_management.repository;

import com.capstone.campus_facility_management.common.enums.BorrowerIncidentType;
import com.capstone.campus_facility_management.entity.BorrowerIncident;
import com.capstone.campus_facility_management.repository.projection.BorrowerIncidentSummaryProjection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface BorrowerIncidentRepository extends JpaRepository<BorrowerIncident, UUID> {

    /**
     * Kiểm tra xem đã tồn tại sự cố theo type cho đơn mượn chưa.
     * Dùng cho NOT_COLLECTED và OVERDUE (một đơn chỉ có 1 sự cố mỗi loại).
     */
    boolean existsByBorrowRequestIdAndType(UUID borrowRequestId, BorrowerIncidentType type);

    /**
     * Kiểm tra xem đã tồn tại sự cố theo type, detail, và SKU chưa.
     * Dùng cho DAMAGED/LOST BY_SERIAL (một SKU chỉ có 1 sự cố mỗi loại per detail).
     */
    boolean existsByBorrowRequestDetailIdAndSkuIdAndType(
            UUID borrowRequestDetailId,
            UUID skuId,
            BorrowerIncidentType type);

    /**
     * Lấy danh sách sự cố của một người dùng, mới nhất trước.
     * Hỗ trợ filter theo type (null = tất cả loại).
     */
    @Query("""
            SELECT i FROM BorrowerIncident i
            WHERE i.userId = :userId
              AND (:type IS NULL OR i.type = :type)
            ORDER BY i.occurredAt DESC, i.createdAt DESC
            """)
    Page<BorrowerIncident> findByUserIdAndOptionalType(
            @Param("userId") UUID userId,
            @Param("type") BorrowerIncidentType type,
            Pageable pageable);

    /**
     * Lấy toàn bộ sự cố (mọi người mượn), mới nhất trước.
     * Hỗ trợ filter theo type và keyword (email người mượn).
     */
    @Query("""
            SELECT i FROM BorrowerIncident i
            WHERE (:type IS NULL OR i.type = :type)
              AND (
                   :keyword IS NULL OR :keyword = ''
                   OR EXISTS (
                       SELECT 1 FROM User u
                       WHERE u.id = i.userId
                         AND LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   )
              )
            ORDER BY i.occurredAt DESC, i.createdAt DESC
            """)
    Page<BorrowerIncident> findAllByOptionalTypeAndKeyword(
            @Param("type") BorrowerIncidentType type,
            @Param("keyword") String keyword,
            Pageable pageable);

    /**
     * Tóm tắt theo người mượn: userId + số sự cố + lần gần nhất.
     * Sắp xếp theo sự cố gần nhất giảm dần. Keyword lọc theo email.
     */
    @Query(
            value = """
                    SELECT i.userId AS userId,
                           COUNT(i) AS incidentCount,
                           COALESCE(SUM(i.quantity), 0) AS equipmentCount,
                           MAX(i.occurredAt) AS lastOccurredAt
                    FROM BorrowerIncident i
                    WHERE (
                           :keyword IS NULL OR :keyword = ''
                           OR EXISTS (
                               SELECT 1 FROM User u
                               WHERE u.id = i.userId
                                 AND LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                           )
                      )
                    GROUP BY i.userId
                    ORDER BY MAX(i.occurredAt) DESC
                    """,
            countQuery = """
                    SELECT COUNT(DISTINCT i.userId)
                    FROM BorrowerIncident i
                    WHERE (
                           :keyword IS NULL OR :keyword = ''
                           OR EXISTS (
                               SELECT 1 FROM User u
                               WHERE u.id = i.userId
                                 AND LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                           )
                      )
                    """
    )
    Page<BorrowerIncidentSummaryProjection> findBorrowerSummaries(
            @Param("keyword") String keyword,
            Pageable pageable);
}
