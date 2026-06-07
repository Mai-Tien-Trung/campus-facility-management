package com.capstone.campus_facility_management.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SelectAvatarRequest {

    // FE gửi lên "MALE" hoặc "FEMALE"
    // Backend tự map sang URL ảnh cố định, không lưu gender vào DB
    @NotNull(message = "Gender is required. Use MALE or FEMALE.")
    private Gender gender;

    public enum Gender {
        MALE, FEMALE
    }
}
