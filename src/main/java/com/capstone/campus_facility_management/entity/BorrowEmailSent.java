package com.capstone.campus_facility_management.entity;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Append-only log của các email đã gửi cho workflow đơn mượn.
 * Unique theo (borrowRequestId, emailType, recipientEmail) — chống gửi trùng.
 *
 * <p>Email reminder (A3, U7) bypass unique constraint bằng cách append date-bucket
 * vào {@code emailType} (vd: {@code "ADMIN_STALE_PENDING:2026-06-02"}).</p>
 */
@Entity
@Table(name = "borrow_email_sent")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowEmailSent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @Column(name = "borrow_request_id", nullable = false)
    private UUID borrowRequestId;

    @Column(name = "email_type", nullable = false, length = 50)
    private String emailType;

    @Column(name = "recipient_email", nullable = false, length = 150)
    private String recipientEmail;

    @CreatedDate
    @Column(name = "sent_at", nullable = false, updatable = false)
    private OffsetDateTime sentAt;
}
