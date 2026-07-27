package com.chubb.claims.support;

import com.chubb.claims.adapter.out.messaging.ClaimEventSender;

import java.util.ArrayList;
import java.util.List;

/**
 * Records what the relay tried to send, and can be told to fail.
 *
 * <p>A fake rather than a mock, for the same reason as everywhere else in this suite: a stub
 * would report whatever it was told to report, whereas this records what actually happened and
 * lets the test assert on it. It also makes the failure path testable without stubbing
 * exceptions onto a framework class.
 */
public class RecordingClaimEventSender implements ClaimEventSender {

    public record Sent(String topic, String key, String payload) {}

    private final List<Sent> sent = new ArrayList<>();
    private RuntimeException failure;

    /** Every subsequent send throws. Used to prove a failed send leaves the row unpublished. */
    public void failWith(RuntimeException failure) {
        this.failure = failure;
    }

    @Override
    public void send(String topic, String key, String payload) {
        if (failure != null) {
            throw failure;
        }
        sent.add(new Sent(topic, key, payload));
    }

    public List<Sent> sent() {
        return List.copyOf(sent);
    }

    public int count() {
        return sent.size();
    }
}
