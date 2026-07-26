package com.chubb.claims.application.port;

import com.chubb.claims.domain.event.ClaimEvent;

import java.util.List;

/**
 * Outbound port for emitting domain events.
 *
 * <p>The production implementation writes to a transactional outbox table in the same
 * database transaction as the claim itself, and a relay ships those rows to Kafka. That is
 * deliberate: a plain {@code kafkaTemplate.send()} inside a transaction can succeed while the
 * transaction rolls back, or fail after it commits, and either way the read side silently
 * diverges from the write side.
 */
public interface DomainEventPublisher {

    void publish(List<ClaimEvent> events);
}
