package com.capstone.campus_facility_management.dto.request;

import com.capstone.campus_facility_management.common.enums.AuditScope;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class CreateAuditSessionRequest {

    @NotBlank(message = "Tên phiếu kiểm kê không được để trống")
    private String name;

    /** Ghi chú lý do / mô tả thêm — không bắt buộc */
    private String notes;

    @NotNull(message = "Scope không được để trống")
    private AuditScope scope;

    /** Optional: giới hạn phiếu theo danh mục thiết bị. */
    private UUID categoryId;

    /** Optional: giới hạn phiếu theo một thiết bị cụ thể. */
    private UUID equipmentId;

    /** Optional: giới hạn phiếu theo nhiều thiết bị cụ thể. Không gửi đồng thời với equipmentId. */
    private List<UUID> equipmentIds;

    /** Optional: giới hạn phiếu theo một lô nhập cụ thể (chỉ áp dụng BY_QUANTITY Phase 1). */
    private UUID batchId;
}
