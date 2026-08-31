package com.capstone.campus_facility_management.entity;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "notifications")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InAppNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 50)
    private String type;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String body;

    @Column(name = "ref_id")
    private UUID refId;

    /** borrow | extension | venue | venue_ext — nới 20 để chứa mã venue. */
    @Column(name = "ref_type", length = 20)
    private String refType;

    @Builder.Default
    @Column(name = "is_read", nullable = false)
    private boolean read = false;

    /** Id đặt sảnh (Integer) — dùng cho thông báo gia hạn / vắng mặt sảnh. */
    @Column(name = "booking_id")
    private Integer bookingId;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
