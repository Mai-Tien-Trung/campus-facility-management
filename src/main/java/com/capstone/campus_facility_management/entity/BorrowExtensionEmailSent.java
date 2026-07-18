package com.capstone.campus_facility_management.entity;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "borrow_extension_email_sent")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowExtensionEmailSent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @Column(name = "extension_id", nullable = false)
    private UUID extensionId;

    @Column(name = "email_type", nullable = false, length = 50)
    private String emailType;

    @Column(name = "recipient_email", nullable = false, length = 150)
    private String recipientEmail;

    @CreatedDate
    @Column(name = "sent_at", nullable = false, updatable = false)
    private OffsetDateTime sentAt;
}
