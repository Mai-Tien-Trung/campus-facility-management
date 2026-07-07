package com.capstone.campus_facility_management.config;

import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.Arrays;

/**
 * Explicit Flyway configuration to ensure migrations run correctly in Spring
 * Boot 4.x.
 * Configured programmatically to bypass auto-configuration ordering issues.
 */
@Configuration
public class FlywayConfig {

    private static final Logger log = LoggerFactory.getLogger(FlywayConfig.class);

    @Bean
    public Flyway flyway(DataSource dataSource) {
        log.info(">>> Flyway: Starting database migration...");
        
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        
        // Fix corrupted schema history - delete ALL problematic entries
        try {
            int deleted = jdbcTemplate.update(
                "DELETE FROM flyway_schema_history WHERE version IN ('20260620000000', '20260621000000')"
            );
            if (deleted > 0) {
                log.info(">>> Deleted {} Flyway entries for potentially corrupted versions", deleted);
            }
        } catch (Exception e) {
            log.warn(">>> Could not fix Flyway entries: {}", e.getMessage());
        }
        
        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .outOfOrder(false)
                .validateOnMigrate(false)
                .load();
        try {
            flyway.repair();
        } catch (Exception e) {
            log.warn(">>> Flyway repair failed (ignored): {}", e.getMessage());
        }
        flyway.migrate();
        return flyway;
    }

    @Bean
    public static BeanFactoryPostProcessor forceFlywayDependency() {
        return beanFactory -> {
            if (beanFactory.containsBeanDefinition("entityManagerFactory")) {
                BeanDefinition bd = beanFactory.getBeanDefinition("entityManagerFactory");
                String[] dependsOn = bd.getDependsOn();
                String[] newDependsOn;
                if (dependsOn == null) {
                    newDependsOn = new String[]{"flyway"};
                } else {
                    newDependsOn = Arrays.copyOf(dependsOn, dependsOn.length + 1);
                    newDependsOn[dependsOn.length] = "flyway";
                }
                bd.setDependsOn(newDependsOn);
                log.info(">>> FlywayConfig: Forced entityManagerFactory to depend on flyway bean");
            }
        };
    }
}
