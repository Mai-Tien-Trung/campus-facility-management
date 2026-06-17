package com.capstone.campus_facility_management.dto.request.borrow;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class ResolveConflictRequest {

    /**
     * Danh sách detailId của các dòng được DUYỆT (người thắng).
     * Phải có ít nhất một phần tử.
     */
    @NotEmpty(message = "Phải chọn ít nhất một dòng để duyệt.")
    private List<UUID> approveDetailIds;

    /**
     * Danh sách detailId của các dòng bị TỪ CHỐI (người thua).
     */
    @NotEmpty(message = "Phải có ít nhất một dòng bị từ chối để giải quyết xung đột.")
    private List<UUID> disapproveDetailIds;

    /**
     * Lý do từ chối chung, áp dụng cho tất cả các dòng trong {@code disapproveDetailIds}.
     */
    @NotBlank(message = "Lý do từ chối không được để trống.")
    private String rejectNote;
}
