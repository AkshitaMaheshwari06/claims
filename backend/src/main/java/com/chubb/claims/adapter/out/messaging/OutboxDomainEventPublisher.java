package com.chubb.claims.adapter.out.messaging;

import com.chubb.claims.application.port.DomainEventPublisher;
import com.chubb.claims.domain.event.ClaimEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Writes domain events to the outbox table. Because this runs inside the caller's
 * {@code @Transactional} boundary, the events and the claim change commit or roll back together.
 */
@Component
public class OutboxDomainEventPublisher implements DomainEventPublisher {

    private final OutboxEventJpaRepository outbox;
    private final ObjectMapper objectMapper;

    OutboxDomainEventPublisher(OutboxEventJpaRepository outbox, ObjectMapper objectMapper) {
        this.outbox = outbox;
        this.objectMapper = objectMapper;
    }

    @Override
    public void publish(List<ClaimEvent> events) {
        for (ClaimEvent event : events) {
            outbox.save(new OutboxEventEntity(
                    event.partitionKey(),
                    event.getClass().getSimpleName(),
                    serialise(event),
                    event.occurredAt()));
        }
    }

    private String serialise(ClaimEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            // Failing loudly is correct: a silently dropped event is a silently wrong dashboard.
            throw new IllegalStateException("could not serialise domain event " + event, e);
        }
    }
}
