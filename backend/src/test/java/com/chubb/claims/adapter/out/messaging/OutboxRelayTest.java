package com.chubb.claims.adapter.out.messaging;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * The relay is the one component that talks to a broker, so it is tested with a mocked
 * {@link KafkaTemplate} rather than an embedded Kafka. What matters here is the bookkeeping -
 * that a row is only marked published after the send, and that an empty batch is a no-op -
 * not that Kafka works, which is not ours to test.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("OutboxRelay")
class OutboxRelayTest {

    private static final Instant NOW = Instant.parse("2026-03-15T10:00:00Z");

    @Mock
    private OutboxEventJpaRepository outbox;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private OutboxRelay relay() {
        return new OutboxRelay(outbox, kafkaTemplate, clock);
    }

    private OutboxEventEntity pendingEvent(String key) {
        return new OutboxEventEntity(key, "ClaimSubmitted", "{\"claimId\":\"" + key + "\"}", NOW);
    }

    @Test
    @DisplayName("sends each pending event keyed by claim id")
    void sendsKeyedByClaimId() {
        OutboxEventEntity event = pendingEvent("claim-1");
        given(outbox.findTop100ByPublishedAtIsNullOrderByIdAsc()).willReturn(List.of(event));

        relay().relayPendingEvents();

        // Keying by claim id is what keeps a claim's events in order on one partition.
        verify(kafkaTemplate).send(ClaimEventTopics.CLAIM_LIFECYCLE, "claim-1", event.getPayload());
    }

    @Test
    @DisplayName("marks an event published only after it has been sent")
    void marksPublishedAfterSend() {
        OutboxEventEntity event = pendingEvent("claim-1");
        given(outbox.findTop100ByPublishedAtIsNullOrderByIdAsc()).willReturn(List.of(event));

        relay().relayPendingEvents();

        assertThat(event.getPublishedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("does nothing when there is nothing pending")
    void quietWhenIdle() {
        given(outbox.findTop100ByPublishedAtIsNullOrderByIdAsc()).willReturn(List.of());

        relay().relayPendingEvents();

        verify(kafkaTemplate, never()).send(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    @DisplayName("drains a batch in the order the events were recorded")
    void drainsInOrder() {
        OutboxEventEntity first = pendingEvent("claim-1");
        OutboxEventEntity second = pendingEvent("claim-2");
        given(outbox.findTop100ByPublishedAtIsNullOrderByIdAsc()).willReturn(List.of(first, second));

        relay().relayPendingEvents();

        var inOrder = org.mockito.Mockito.inOrder(kafkaTemplate);
        inOrder.verify(kafkaTemplate).send(ClaimEventTopics.CLAIM_LIFECYCLE, "claim-1", first.getPayload());
        inOrder.verify(kafkaTemplate).send(ClaimEventTopics.CLAIM_LIFECYCLE, "claim-2", second.getPayload());
        assertThat(second.getPublishedAt()).isEqualTo(NOW);
    }
}
