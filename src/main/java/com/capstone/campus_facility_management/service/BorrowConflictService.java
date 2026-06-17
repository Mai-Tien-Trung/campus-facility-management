package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.borrow.ResolveConflictRequest;
import com.capstone.campus_facility_management.dto.response.borrow.ConflictGroupResponse;
import com.capstone.campus_facility_management.dto.response.borrow.ConflictSummaryResponse;

import java.util.List;

/**
 * Phát hiện và giải quyết xung đột mượn thiết bị ở cấp độ dòng thiết bị.
 *
 * <p>Xung đột xảy ra khi tổng số lượng yêu cầu PENDING cho cùng thiết bị
 * trong một khung thời gian trùng lặp vượt quá lượng cung hiệu lực.</p>
 */
public interface BorrowConflictService {

    /**
     * Lấy danh sách tất cả nhóm xung đột đang mở.
     * Mỗi nhóm gồm các dòng PENDING tranh nhau cùng thiết bị trong cùng khung giờ.
     *
     * @return danh sách nhóm xung đột, sắp xếp theo khung giờ sớm nhất trước
     */
    List<ConflictGroupResponse> getConflictGroups();

    /**
     * Trả về thống kê tóm tắt để hiển thị badge đếm trên tab Xung đột.
     */
    ConflictSummaryResponse getSummary();

    /**
     * Giải quyết xung đột trong một thao tác nguyên tử:
     * duyệt các dòng thắng và từ chối tất cả dòng thua với cùng một lý do.
     *
     * @param request chứa approveDetailIds, disapproveDetailIds và rejectNote
     */
    void resolveConflict(ResolveConflictRequest request);
}
