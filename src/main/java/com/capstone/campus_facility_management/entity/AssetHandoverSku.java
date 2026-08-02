package com.capstone.campus_facility_management.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

/**
 * Từng SKU cụ thể được chuyển giao trong một AssetHandoverRequest (BY_SERIAL).
 */
@Entity
@Table(name = "asset_handover_skus")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AssetHandoverSku {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "handover_id", nullable = false)
    private AssetHandoverRequest handoverRequest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sku_id", nullable = false)
    private EquipmentSku sku;

    /** Cache mã barcode để không join khi hiển thị */
    @Column(name = "sku_code", nullable = false, length = 50)
    private String skuCode;
}
