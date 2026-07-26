package com.chubb.claims.adapter.out.messaging;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * One pending domain event, written in the same transaction as the claim that produced it.
 *
 * <p>This is the transactional outbox. A relay reads unpublished rows and ships them to Kafka.
 * The alternative — calling {@code kafkaTemplate.send()} from the service — has two failure
 * modes that both corrupt the read side: the send succeeds and the transaction then rolls back
 * (an event for a claim change that never happened), or the transaction commits and the send
 * fails (a claim change no downstream consumer ever hears about).
 */
@Entity
@Table(name = "outbox_event", indexes = {
        @Index(name = "idx_outbox_unpublished", columnList = "published_at, id")
})
public class OutboxEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    /** Kafka message key. Claim id, so all events for one claim land on one partition in order. */
    @Column(name = "partition_key", nullable = false, length = 64)
    private String partitionKey;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(name = "payload", nullable = false, length = 8000)
    private String payload;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    /** Null until the relay has successfully handed the event to Kafka. */
    @Column(name = "published_at")
    private Instant publishedAt;

    protected OutboxEventEntity() {
        // required by JPA
    }

    OutboxEventEntity(String partitionKey, String eventType, String payload, Instant occurredAt) {
        this.partitionKey = partitionKey;
        this.eventType = eventType;
        this.payload = payload;
        this.occurredAt = occurredAt;
    }

    void markPublished(Instant at) {
        this.publishedAt = at;
    }

    public Long getId() { return id; }
    public String getPartitionKey() { return partitionKey; }
    public String getEventType() { return eventType; }
    public String getPayload() { return payload; }
    public Instant getOccurredAt() { return occurredAt; }
    public Instant getPublishedAt() { return publishedAt; }
}
