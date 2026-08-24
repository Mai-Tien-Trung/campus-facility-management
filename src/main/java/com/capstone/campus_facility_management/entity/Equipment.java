package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "equipment")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Equipment extends BaseEntity {

    @Column(nullable = false, length = 150)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "image_url", columnDefinition = "TEXT")
    private String imageUrl;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private EquipmentCategory category;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "brand_id")
    private EquipmentBrand brand;

    @Enumerated(EnumType.STRING)
    @Column(name = "management_type", nullable = false, length = 15)
    private ManagementType managementType;

    @Column(name = "total_quantity", nullable = false)
    @Builder.Default
    private int totalQuantity = 0;

    @Column(name = "available_quantity", nullable = false)
    @Builder.Default
    private int availableQuantity = 0;

    /** BY_QUANTITY: đơn vị chờ bán/thanh lý sau khi không sửa được */
    @Column(name = "for_sale_quantity", nullable = false)
    @Builder.Default
    private int forSaleQuantity = 0;

    /**
     * Soft delete — null = đang hoạt động.
     * @SQLRestriction("deleted_at IS NULL") tự động filter các query JPA thông thường.
     * Với @Query JPQL tùy chỉnh: thêm điều kiện e.deletedAt IS NULL tường minh để chắc ăn.
     */
    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    /**
     * Danh sách SKU — chỉ dùng cho equipment loại BY_SERIAL.
     * BY_QUANTITY không có SKU.
     * KHÔNG thêm @OneToMany audits ở đây cho đến khi EquipmentAudit.java được tạo.
     */
    @OneToMany(mappedBy = "equipment", cascade = CascadeType.ALL, orphanRemoval = false)
    @Builder.Default
    private List<EquipmentSku> skus = new ArrayList<>();
}
