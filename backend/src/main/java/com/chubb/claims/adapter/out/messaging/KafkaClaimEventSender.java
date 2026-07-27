package com.chubb.claims.adapter.out.messaging;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * The only class in the codebase that touches Kafka.
 *
 * <p>Sends are blocking on purpose. The relay must not mark a row published until the broker has
 * acknowledged it, and a fire-and-forget send would let the row be marked while the message is
 * still in the producer buffer — losing the event if the process dies. Blocking here costs the
 * relay a little throughput and buys the guarantee the outbox exists for.
 */
@Component
@ConditionalOnProperty(name = "claims.kafka.enabled", havingValue = "true")
class KafkaClaimEventSender implements ClaimEventSender {

    private final KafkaTemplate<String, String> kafkaTemplate;

    KafkaClaimEventSender(KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void send(String topic, String key, String payload) {
        kafkaTemplate.send(topic, key, payload).join();
    }
}
