package com.chubb.claims.adapter.out.messaging;

/**
 * Kafka topic names.
 *
 * <p>A single topic for the whole claim lifecycle, keyed by claim id. One topic per event type
 * would lose the ordering guarantee between, say, {@code ClaimApproved} and {@code ClaimSettled}
 * for the same claim, which is exactly the ordering a projection needs.
 */
public final class ClaimEventTopics {

    public static final String CLAIM_LIFECYCLE = "chubb.claims.lifecycle.v1";

    private ClaimEventTopics() {
    }
}
