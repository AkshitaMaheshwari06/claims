package com.chubb.claims.adapter.out.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

/**
 * Ships outbox rows to Kafka and marks them published.
 *
 * <p>Delivery is at-least-once by design: if the broker acknowledges but this process dies
 * before the row is marked, the event is sent again on the next poll. Consumers are therefore
 * required to be idempotent — the event carries the claim id and the occurrence time, which is
 * enough for a projection to discard a replay.
 *
 * <p>Disabled by default ({@code claims.kafka.enabled=false}) so the application starts with no
 * broker running. Turn it on with the {@code kafka} profile and the supplied docker-compose.
 * The write path is unchanged either way: events always reach the outbox.
 */
@Component
@ConditionalOnProperty(name = "claims.kafka.enabled", havingValue = "true")
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventJpaRepository outbox;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final Clock clock;

    @Autowired
    OutboxRelay(OutboxEventJpaRepository outbox, KafkaTemplate<String, String> kafkaTemplate, Clock clock) {
        this.outbox = outbox;
        this.kafkaTemplate = kafkaTemplate;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${claims.kafka.relay-interval-ms:1000}")
    @Transactional
    public void relayPendingEvents() {
        List<OutboxEventEntity> pending = outbox.findTop100ByPublishedAtIsNullOrderByIdAsc();
        for (OutboxEventEntity event : pending) {
            kafkaTemplate.send(ClaimEventTopics.CLAIM_LIFECYCLE, event.getPartitionKey(), event.getPayload());
            event.markPublished(clock.instant());
        }
        if (!pending.isEmpty()) {
            log.info("relayed {} claim events to {}", pending.size(), ClaimEventTopics.CLAIM_LIFECYCLE);
        }
    }
}
