package com.chubb.claims.adapter.out.messaging;

import com.chubb.claims.support.RecordingClaimEventSender;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

/**
 * The relay's job is bookkeeping, not messaging: send, then mark published, in that order.
 * That ordering is the whole reason the outbox exists, so it is what these tests assert.
 *
 * <p>The broker is a hand-written fake ({@link RecordingClaimEventSender}) rather than a mocked
 * {@code KafkaTemplate}. Mocking a large framework class is fragile — it breaks on JDK and
 * Mockito upgrades, because inline mocking depends on JVM internals that are being progressively
 * restricted. The narrow {@link ClaimEventSender} port avoids that entirely, and it is better
 * design regardless: the relay depends on one method rather than on Spring Kafka.
 *
 * <p>Mockito is still used for {@link OutboxEventJpaRepository}, which is an interface — proxying
 * an interface has none of the same constraints.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("OutboxRelay")
class OutboxRelayTest {

    private static final Instant NOW = Instant.parse("2026-03-15T10:00:00Z");

    @Mock
    private OutboxEventJpaRepository outbox;

    private final RecordingClaimEventSender sender = new RecordingClaimEventSender();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private OutboxRelay relay() {
        return new OutboxRelay(outbox, sender, clock);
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

        // Keying by claim id is what keeps a claim's events in order on one partition. Without it
        // ClaimApproved and ClaimSettled can land on different partitions and arrive out of order.
        assertThat(sender.sent()).containsExactly(
                new RecordingClaimEventSender.Sent(
                        ClaimEventTopics.CLAIM_LIFECYCLE, "claim-1", event.getPayload()));
    }

    @Test
    @DisplayName("marks a row published only after the broker has accepted it")
    void marksPublishedAfterSend() {
        OutboxEventEntity event = pendingEvent("claim-1");
        given(outbox.findTop100ByPublishedAtIsNullOrderByIdAsc()).willReturn(List.of(event));

        relay().relayPendingEvents();

        assertThat(event.getPublishedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("leaves the row unpublished when the send fails, so the next poll retries it")
    void leavesRowUnpublishedOnFailure() {
        OutboxEventEntity event = pendingEvent("claim-1");
        given(outbox.findTop100ByPublishedAtIsNullOrderByIdAsc()).willReturn(List.of(event));
        sender.failWith(new IllegalStateException("broker unavailable"));

        assertThatThrownBy(() -> relay().relayPendingEvents())
                .isInstanceOf(IllegalStateException.class);

        // This is the property that makes delivery at-least-once rather than at-most-once.
        // Marking first and sending second would silently drop the event on any broker outage.
        assertThat(event.getPublishedAt()).isNull();
    }

    @Test
    @DisplayName("relays a batch in the order the events occurred")
    void relaysBatchInOrder() {
        given(outbox.findTop100ByPublishedAtIsNullOrderByIdAsc())
                .willReturn(List.of(pendingEvent("claim-1"), pendingEvent("claim-2"), pendingEvent("claim-3")));

        relay().relayPendingEvents();

        assertThat(sender.sent())
                .extracting(RecordingClaimEventSender.Sent::key)
                .containsExactly("claim-1", "claim-2", "claim-3");
    }

    @Test
    @DisplayName("does nothing when there is nothing pending")
    void emptyBatchIsANoOp() {
        given(outbox.findTop100ByPublishedAtIsNullOrderByIdAsc()).willReturn(List.of());

        relay().relayPendingEvents();

        // The relay polls every second. A no-op must stay a no-op, or the log fills with noise
        // and a real relay problem becomes invisible.
        assertThat(sender.count()).isZero();
    }
}
