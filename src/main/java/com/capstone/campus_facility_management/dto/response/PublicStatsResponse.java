package com.capstone.campus_facility_management.dto.response;

import lombok.Builder;
import lombok.Data;

/**
 * Số liệu tổng quan hiển thị trên trang landing (khách chưa đăng nhập vẫn xem được).
 *
 * Chỉ chứa số đếm, không kèm bất kỳ thông tin định danh nào (tên phòng, tên giảng
 * viên, mã đơn...) vì endpoint này permitAll — ai cũng gọi được.
 */
@Data
@Builder
public class PublicStatsResponse {

    /** Số loại thiết bị còn hoạt động (không tính bản ghi đã soft delete). */
    private long equipmentTypes;

    /** Số phòng / sảnh chưa bị lưu trữ (ARCHIVED). */
    private long venues;

    /** Số giảng viên đang hoạt động (role = 'user'). */
    private long lecturers;

    /** Tổng số yêu cầu (mượn thiết bị + đặt sảnh) tạo trong 30 ngày gần nhất. */
    private long requestsLast30Days;
}
