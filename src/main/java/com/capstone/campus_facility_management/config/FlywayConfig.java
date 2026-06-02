package com.capstone.campus_facility_management.config;

import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

/**
 * Explicit Flyway configuration to ensure migrations run correctly in Spring Boot 4.x.
 * Configured programmatically to bypass auto-configuration ordering issues.
 */
@Configuration
public class FlywayConfig {

    private static final Logger log = LoggerFactory.getLogger(FlywayConfig.class);

    @Bean
    public Flyway flyway(DataSource dataSource) {
        log.info(">>> Flyway: Starting database migration...");
        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .outOfOrder(false)
                .validateOnMigrate(false)   // Dev only: bỏ qua checksum mismatch
                .load();
        // Repair trước để xoá các failed migration entries khỏi schema history
        flyway.repair();
        flyway.migrate();
        return flyway;
    }
}
