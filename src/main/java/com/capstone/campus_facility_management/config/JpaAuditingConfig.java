package com.capstone.campus_facility_management.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * JPA Auditing configuration.
 * Provides a custom DateTimeProvider that returns OffsetDateTime (system default offset)
 * so @CreatedDate and @LastModifiedDate work with OffsetDateTime fields in BaseEntity.
 * The default provider returns LocalDateTime, which Spring Data cannot convert to OffsetDateTime.
 */
@Configuration
@EnableJpaAuditing(dateTimeProviderRef = "offsetDateTimeProvider")
public class JpaAuditingConfig {

    @Bean
    public DateTimeProvider offsetDateTimeProvider() {
        return () -> Optional.of(OffsetDateTime.now());
    }
}
