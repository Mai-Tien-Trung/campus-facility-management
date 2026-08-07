package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Yêu cầu bàn giao tài sản giữa hai người mượn trong trường hợp đơn OVERDUE.
 *
 * <p>Người mượn A (overdue) tạo yêu cầu bàn giao cho người mượn B (APPROVED tiếp theo).
 * Người mượn B có thể chấp nhận (ACCEPTED) hoặc từ chối (REJECTED).</p>
 *
 * <ul>
 *   <li>BY_QUANTITY: {@code transferQuantity} xác định số lượng bàn giao.</li>
 *   <li>BY_SERIAL: {@code skus} liệt kê từng SKU được chuyển giao.</li>
 * </ul>
 */
@Entity
@Table(name = "asset_handover_requests")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AssetHandoverRequest {

    public enum HandoverStatus {
        /** Chờ borrower B quyết định */
        PENDING,
        /** Borrower B đã chấp nhận */
        ACCEPTED,
        /** Borrower B từ chối */
        REJECTED,
        /** Đã hủy (admin/A hủy trước khi B quyết định) */
        CANCELLED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_borrow_id", nullable = false)
    private BorrowRequest fromBorrow;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "to_borrow_id", nullable = false)
    private BorrowRequest toBorrow;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_detail_id", nullable = false)
    private BorrowRequestDetail fromDetail;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "to_detail_id", nullable = false)
    private BorrowRequestDetail toDetail;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "equipment_id", nullable = false)
    private Equipment equipment;

    @Enumerated(EnumType.STRING)
    @Column(name = "management_type", nullable = false, length = 15)
    private ManagementType managementType;

    /** BY_QUANTITY: số lượng bàn giao. BY_SERIAL: null (xem skus). */
    @Column(name = "transfer_quantity")
    private Integer transferQuantity;

    /** BY_QUANTITY: số thiết bị tốt trong lô bàn giao (khai báo bởi A). */
    @Column(name = "good_quantity")
    private Integer goodQuantity;

    /** BY_QUANTITY: số thiết bị hỏng trong lô bàn giao (khai báo bởi A). */
    @Column(name = "damaged_quantity")
    private Integer damagedQuantity;

    /** BY_QUANTITY: số thiết bị mất trong lô bàn giao (khai báo bởi A). */
    @Column(name = "lost_quantity")
    private Integer lostQuantity;

    /** BY_QUANTITY: số thiết bị tốt được B xác nhận khi chấp nhận (final). */
    @Column(name = "accepted_good_quantity")
    private Integer acceptedGoodQuantity;

    /** BY_QUANTITY: số thiết bị hỏng được B xác nhận khi chấp nhận (final). */
    @Column(name = "accepted_damaged_quantity")
    private Integer acceptedDamagedQuantity;

    /** BY_QUANTITY: số thiết bị mất được B xác nhận khi chấp nhận (final). */
    @Column(name = "accepted_lost_quantity")
    private Integer acceptedLostQuantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    @Builder.Default
    private HandoverStatus status = HandoverStatus.PENDING;

    @Column(name = "reject_reason", columnDefinition = "TEXT")
    private String rejectReason;

    /** Ghi chú của borrower A khi tạo yêu cầu */
    @Column(name = "borrower_note", columnDefinition = "TEXT")
    private String borrowerNote;

    @Column(name = "decided_at")
    private OffsetDateTime decidedAt;

    /** Borrower B người quyết định chấp nhận/từ chối */
    @Column(name = "decided_by")
    private UUID decidedBy;

    /** Borrower A hoặc admin tạo yêu cầu */
    @Column(name = "created_by")
    private UUID createdBy;

    @OneToMany(mappedBy = "handoverRequest", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<AssetHandoverSku> skus = new ArrayList<>();

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
