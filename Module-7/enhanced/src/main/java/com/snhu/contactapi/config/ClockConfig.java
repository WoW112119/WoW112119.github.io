package com.snhu.contactapi.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the application's clock. Code that needs the current time asks for
 * this bean instead of calling LocalDateTime.now() directly, so tests can
 * substitute a fixed clock and stay deterministic.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
