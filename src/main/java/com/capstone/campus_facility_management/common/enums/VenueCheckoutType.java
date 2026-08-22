package com.capstone.campus_facility_management.common.enums;

/**
 * Cách một booking được chuyển sang trạng thái hoàn thành.
 */
public enum VenueCheckoutType {
    /** Người dùng chủ động trả phòng trước giờ kết thúc. */
    MANUAL,
    /** Hệ thống tự hoàn thành khi booking đã hết giờ. */
    AUTO
}
