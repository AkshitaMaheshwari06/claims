package com.chubb.claims.support;

import org.springframework.kafka.support.SendResult;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

/**
 * Fake Kafka template for testing. Tracks all sends without actually contacting a broker.
 * Following the copilot-instructions: "Fakes, not mocks, for the outbound ports".
 */
public class FakeKafkaTemplate {

    private final List<SentMessage> sent = new ArrayList<>();

    public record SentMessage(String topic, String key, String value) {}

    public Future<SendResult<String, String>> send(String topic, String key, String value) {
        sent.add(new SentMessage(topic, key, value));

        // Return a completed future immediately
        CompletableFuture<SendResult<String, String>> future = new CompletableFuture<>();
        future.complete(null);

        return future;
    }

    public List<SentMessage> getSent() {
        return List.copyOf(sent);
    }

    public void clear() {
        sent.clear();
    }

    public boolean hasBeenSent(String topic, String key, String value) {
        return sent.contains(new SentMessage(topic, key, value));
    }

    public int getMessageCount() {
        return sent.size();
    }
}
