package com.chubb.claims;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Chubb APAC claims platform.
 *
 * <p>Scheduling is enabled for the outbox relay. The relay itself is conditional on
 * {@code claims.kafka.enabled}, so with the default configuration nothing is scheduled and the
 * application needs no broker to start.
 */
@SpringBootApplication
@EnableScheduling
public class ClaimsPlatformApplication {

    public static void main(String[] args) {
        SpringApplication.run(ClaimsPlatformApplication.class, args);
    }
}
