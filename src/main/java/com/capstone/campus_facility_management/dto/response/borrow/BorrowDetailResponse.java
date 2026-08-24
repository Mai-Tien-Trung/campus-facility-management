package com.capstone.campus_facility_management.dto.response.borrow;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

/**
 * Response for a single equipment line inside a borrow request.
 * Contains admin decision fields and the list of assigned SKUs (BY_SERIAL).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowDetailResponse {

    private UUID id;
    private UUID equipmentId;
    private String equipmentName;
    private ManagementType managementType;
    private int requestedQuantity;
    /** Tổng số lượng thiết bị trong hệ thống (catalog total). */
    private int totalQuantity;
    /** Số lượng hiện có trên kệ kho (physical). */
    private int availableQuantity;
    /** True khi admin đã trừ kho thủ công trước khi duyệt. */
    private boolean inventoryDeducted;
    /** Số lượng admin đã trừ trên đơn; 0 khi inventoryDeducted = false. */
    private int deductedQuantity;
    /** Serial loại khỏi FIFO lúc duyệt (BY_SERIAL). */
    private List<UUID> excludedSkuIds;
    /** Units still held; decreases on early/full return confirm. */
    private int outstandingQuantity;
    private boolean confirmedByAdmin;
    private boolean disapprovedByAdmin;
    private String disapproveNote;
    /** True khi dòng đã bàn giao (kho hoặc A→B); đơn → BORROWED khi mọi dòng confirmed đều true. */
    private boolean handoverConfirmedByAdmin;
    private boolean returnConfirmedByAdmin;
    /** User đã nộp một batch trả (có thể partial) cho dòng này, chờ admin. */
    @JsonProperty("returnSubmitted")
    private boolean returnSubmitted;
    private String returnImageUrl;
    private String returnNote;
    private ItemCondition returnCondition;
    private List<BorrowAssignedSkuResponse> assignedSkus;

    /** Phân bổ số lượng theo tình trạng — chỉ có giá trị với thiết bị BY_QUANTITY. */
    private List<QuantityBreakdownResponse> quantityBreakdown;

    /**
     * Tình trạng người mượn báo cáo (BY_QUANTITY). Khác {@link #quantityBreakdown} sau khi admin xác nhận.
     */
    private List<QuantityBreakdownResponse> lecturerQuantityBreakdown;

    /**
     * True khi dòng này đang tranh chấp với ít nhất một dòng khác có cùng thiết bị
     * và khung thời gian trùng lặp vượt quá khả năng cung cấp.
     * Được set bởi service sau khi mapping, không phải từ entity trực tiếp.
     */
    private boolean isConflict;

    /**
     * Số lượng gốc trước khi bị cắt giảm tự động trong quá trình bàn giao kho.
     * NULL nếu không xảy ra cắt giảm.
     */
    private Integer originalRequestedQuantity;

    /**
     * Ghi chú giải thích lý do cắt giảm số lượng tự động.
     * NULL nếu không xảy ra cắt giảm. Hiển thị cho cả user và admin.
     */
    private String quantityReductionNote;

    /**
     * Nơi lấy thiết bị (set lúc admin duyệt). Null nếu chưa duyệt / chưa gán.
     * Chỉ hiển thị — không liên quan inventory.
     */
    private String pickupLocation;
}
