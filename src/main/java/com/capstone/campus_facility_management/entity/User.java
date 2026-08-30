package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User extends BaseEntity {

    @Column(length = 100)
    private String fullName;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    @Column(nullable = false, length = 255)
    private String passwordHash;

    @Column(nullable = false, length = 10)
    private String role;

    @Column
    private String avatarUrl;

    @Column(length = 30)
    private String phoneNumber;

    @Builder.Default
    @Column(nullable = false)
    private boolean isActive = true;

    @Builder.Default
    @Column(nullable = false)
    private boolean mustChangePassword = true;

    /**
     * Quyền quản lý tài khoản cấp cao. Chỉ có ý nghĩa với role ADMIN.
     * Admin thường (false) vẫn dùng được các module quản trị nghiệp vụ nhưng
     * không được tạo, import hoặc thay đổi trạng thái tài khoản.
     */
    @Builder.Default
    @Column(name = "is_super_admin", nullable = false)
    private boolean isSuperAdmin = false;

    @Builder.Default
    @Column(name = "credibility_tokens", nullable = false)
    private Integer credibilityTokens = 100;
}
