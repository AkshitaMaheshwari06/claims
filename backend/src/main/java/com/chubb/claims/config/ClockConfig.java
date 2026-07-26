package com.chubb.claims.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Time as an injectable dependency.
 *
 * <p>UTC rather than local time: Chubb APAC spans six markets and storing anything other than
 * UTC instants makes "claims older than 48 hours" mean six different things. Presentation
 * converts to the user's zone; the domain never sees a local time.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock systemClock() {
        return Clock.systemUTC();
    }
}
