package com.chubb.claims.support;

import com.chubb.claims.application.port.DomainEventPublisher;
import com.chubb.claims.domain.event.ClaimEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Captures published events so tests can assert on what the system announced, not just on what
 * it stored. If an approval stops emitting {@code ClaimApproved}, every downstream projection
 * breaks — so that is worth a test.
 */
public class RecordingEventPublisher implements DomainEventPublisher {

    private final List<ClaimEvent> published = new ArrayList<>();

    @Override
    public void publish(List<ClaimEvent> events) {
        published.addAll(events);
    }

    public List<ClaimEvent> published() {
        return List.copyOf(published);
    }

    public List<Class<?>> publishedTypes() {
        return published.stream().map(event -> (Class<?>) event.getClass()).toList();
    }

    public void clear() {
        published.clear();
    }
}
