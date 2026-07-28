package com.capstone.campus_facility_management.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Provides a {@link Clock} bean used by venue booking, extension, and penalty flows
 * so tests can inject a {@link Clock#fixed(java.time.Instant, java.time.ZoneId)} instance
 * without touching production wall-clock time.
 *
 * <p>Production default: {@link Clock#systemUTC()}.</p>
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock systemClock() {
        return Clock.systemUTC();
    }
}
