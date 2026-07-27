package com.chubb.claims.adapter.out.messaging;

/**
 * The single operation the relay needs from a broker: send a keyed message.
 *
 * <p>This interface exists so {@link OutboxRelay} depends on one method rather than on
 * {@code KafkaTemplate}, a large framework class with a generic signature. The relay's job is
 * bookkeeping — send, then mark published — and that logic is worth testing without a broker
 * and without mocking a framework type.
 */
public interface ClaimEventSender {

    /**
     * Sends one event. Returns normally on success and throws on failure; the caller relies on
     * the exception to leave the row unpublished so the next poll retries it.
     */
    void send(String topic, String key, String payload);
}
