package com.capstone.campus_facility_management.dev;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;

/**
 * Wipes all data except users / equipment_categories / equipment_brands,
 * then re-seeds inventory + sample borrow + schedule-conflict rows.
 *
 * <pre>mvn spring-boot:run -Dspring-boot.run.profiles=dev-db-reset</pre>
 */
@Slf4j
@Component
@Profile("dev-db-reset")
@RequiredArgsConstructor
public class DevDatabaseResetRunner implements CommandLineRunner {

    private final DataSource dataSource;

    @Override
    public void run(String... args) throws Exception {
        log.warn("=== DEV DB RESET: truncating transactional tables (keeping users + categories) ===");
        try (Connection conn = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(
                    conn,
                    new ClassPathResource("dev/dev-reset-inventory-borrow.sql"));
        }
        log.warn("=== DEV DB RESET complete — inventory + borrow/conflict demo data loaded ===");
        System.exit(0);
    }
}
