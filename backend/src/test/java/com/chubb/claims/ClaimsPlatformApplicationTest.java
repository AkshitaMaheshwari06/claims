package com.chubb.claims;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves the container starts and the ports are bound to exactly one adapter each. Cheap, and it
 * catches the class of mistake - a missing bean, two competing implementations of a port, a
 * broken property placeholder - that no slice test can see.
 */
@SpringBootTest
@TestPropertySource(properties = "claims.seed-data=false")
@DisplayName("Application context")
class ClaimsPlatformApplicationTest {

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("starts with one implementation bound to each outbound port")
    void wiresPortsToSingleAdapters() {
        assertThat(context.getBeanNamesForType(
                com.chubb.claims.application.port.ClaimRepository.class)).hasSize(1);
        assertThat(context.getBeanNamesForType(
                com.chubb.claims.application.port.DomainEventPublisher.class)).hasSize(1);
        assertThat(context.getBeanNamesForType(
                com.chubb.claims.application.port.IdempotencyStore.class)).hasSize(1);
    }

    @Test
    @DisplayName("leaves the Kafka relay out when messaging is disabled")
    void relayIsOptional() {
        // The application must start with no broker running; that is what makes the walkthrough
        // a single command rather than a docker-compose troubleshooting session.
        assertThat(context.getBeanNamesForType(
                com.chubb.claims.adapter.out.messaging.OutboxRelay.class)).isEmpty();
    }
}
