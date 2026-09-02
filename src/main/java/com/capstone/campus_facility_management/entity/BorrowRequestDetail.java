package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Entity
@Table(name = "borrow_request_lines")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowRequestDetail extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id", nullable = false)
    private BorrowRequest borrowRequest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "equipment_id", nullable = false)
    private Equipment equipment;

    @Column(name = "quantity", nullable = false)
    private int requestedQuantity;

    /**
     * Units still held by the borrower. Starts equal to {@link #requestedQuantity};
     * decreases when admin confirms an early/full return batch.
     */
    @Builder.Default
    @Column(name = "outstanding_quantity", nullable = false)
    private int outstandingQuantity = 0;

    /**
     * Set when the user submits a (possibly partial) return for this line;
     * cleared after admin confirms that batch.
     */
    @Column(name = "return_submitted_at")
    private OffsetDateTime returnSubmittedAt;

    @Builder.Default
    @Column(name = "confirmed_by_admin", nullable = false)
    private boolean confirmedByAdmin = false;

    @Builder.Default
    @Column(name = "disapproved_by_admin", nullable = false)
    private boolean disapprovedByAdmin = false;

    @Column(name = "disapprove_note", columnDefinition = "TEXT")
    private String disapproveNote;

    /**
     * True khi dòng đã được bàn giao thực tế cho người mượn
     * (admin bàn giao từ kho, hoặc chấp nhận bàn giao A→B).
     * Đơn chỉ chuyển {@code BORROWED} khi mọi dòng confirmed đều đã bàn giao.
     */
    @Builder.Default
    @Column(name = "handover_confirmed_by_admin", nullable = false)
    private boolean handoverConfirmedByAdmin = false;

    @Builder.Default
    @Column(name = "return_confirmed_by_admin", nullable = false)
    private boolean returnConfirmedByAdmin = false;

    @Column(name = "return_image_url", columnDefinition = "TEXT")
    private String returnImageUrl;

    @Column(name = "return_note", columnDefinition = "TEXT")
    private String returnNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "return_condition", length = 15)
    private ItemCondition returnCondition;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    /**
     * True khi admin đã giảm số lượng / chọn serial trên dòng trước khi duyệt
     * (chỉ đơn thường, không phải đơn khẩn cấp). Không trừ tồn kho vật lý —
     * {@code availableQuantity} chỉ thay đổi lúc bàn giao.
     */
    @Builder.Default
    @Column(name = "inventory_deducted", nullable = false)
    private boolean inventoryDeducted = false;

    /**
     * Số lượng admin đã trừ trên đơn (7 − 4 = trừ 4). 0 khi {@code inventoryDeducted = false}.
     */
    @Builder.Default
    @Column(name = "deducted_quantity", nullable = false)
    private int deductedQuantity = 0;

    /**
     * Serial admin chọn để loại khỏi FIFO lúc duyệt (BY_SERIAL).
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "excluded_sku_ids", columnDefinition = "jsonb")
    @Builder.Default
    private List<UUID> excludedSkuIds = new ArrayList<>();

    /**
     * Số lượng gốc trước khi bị cắt giảm tự động trong quá trình bàn giao kho.
     * NULL nếu không xảy ra cắt giảm.
     */
    @Column(name = "original_requested_quantity")
    private Integer originalRequestedQuantity;

    /**
     * Ghi chú giải thích lý do cắt giảm số lượng tự động (warehouse auto-cut).
     * NULL nếu không xảy ra cắt giảm.
     */
    @Column(name = "quantity_reduction_note", columnDefinition = "TEXT")
    private String quantityReductionNote;

    /**
     * Nơi giáo viên đến lấy thiết bị — set lúc admin duyệt dòng.
     * Chỉ thông tin hiển thị; không liên quan tồn kho / inventory.
     */
    @Column(name = "pickup_location", length = 200)
    private String pickupLocation;

    @OneToMany(mappedBy = "borrowRequestDetail", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<BorrowDetailSku> assignedSkus = new ArrayList<>();

    /**
     * Phân bổ số lượng theo tình trạng — chỉ dùng cho BY_QUANTITY.
     * Tổng quantity = requestedQuantity khi người dùng báo cáo đầy đủ.
     */
    @OneToMany(mappedBy = "borrowRequestDetail", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<BorrowReturnQuantityBreakdown> quantityBreakdown = new ArrayList<>();

    /**
     * Tình trạng người mượn báo cáo (BY_QUANTITY), cộng dồn qua các batch trả.
     * Không bị ghi đè khi admin xác nhận khác.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "lecturer_quantity_breakdown", columnDefinition = "jsonb")
    @Builder.Default
    private List<ConditionQuantitySnapshot> lecturerQuantityBreakdown = new ArrayList<>();

    /**
     * Trả về map condition → quantity từ breakdown hiện tại (BY_QUANTITY).
     * Trả về empty map nếu chưa có breakdown.
     */
    public Map<ItemCondition, Integer> getQuantityBreakdownMap() {
        return quantityBreakdown.stream()
                .collect(Collectors.toMap(
                        BorrowReturnQuantityBreakdown::getCondition,
                        BorrowReturnQuantityBreakdown::getQuantity,
                        Integer::sum));
    }

    /**
     * Heal legacy rows where {@code outstanding_quantity} was left at 0 after migration/default.
     * Call before early-return validation or inventory math.
     */
    public void ensureOutstandingInitialized() {
        if (!returnConfirmedByAdmin && outstandingQuantity <= 0 && requestedQuantity > 0) {
            if (returnSubmittedAt != null) {
                return;
            }
            outstandingQuantity = requestedQuantity;
        }
    }

    /** Units still held; heals unsynced 0 when the line is not fully returned. */
    public int effectiveOutstandingQuantity() {
        if (returnConfirmedByAdmin) {
            return 0;
        }
        if (outstandingQuantity <= 0 && requestedQuantity > 0) {
            if (returnSubmittedAt != null) {
                return 0;
            }
            return requestedQuantity;
        }
        return Math.max(0, outstandingQuantity);
    }
}
