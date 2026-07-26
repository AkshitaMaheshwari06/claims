package com.chubb.claims.domain.event;

import com.chubb.claims.domain.ClaimId;
import com.chubb.claims.domain.ClaimStatus;
import com.chubb.claims.domain.Money;

import java.time.Instant;

/**
 * Facts that have already happened to a claim, in the past tense.
 *
 * <p>Sealed so that every consumer switch is exhaustive at compile time: adding an event
 * type breaks the build at each place that must decide what to do about it, rather than
 * silently falling through a default branch in production.
 */
public sealed interface ClaimEvent {

    ClaimId claimId();

    Instant occurredAt();

    /** Kafka key. Partitioning by claim id preserves per-claim ordering. */
    default String partitionKey() {
        return claimId().toString();
    }

    record ClaimSubmitted(ClaimId claimId, String policyNumber, String claimantId,
                          Money estimatedLoss, Instant occurredAt) implements ClaimEvent {}

    record ClaimTriaged(ClaimId claimId, Money openingReserve, Instant occurredAt) implements ClaimEvent {}

    record ClaimAssigned(ClaimId claimId, String officerId, Instant occurredAt) implements ClaimEvent {}

    record AssessmentStarted(ClaimId claimId, String officerId, Instant occurredAt) implements ClaimEvent {}

    record InformationRequested(ClaimId claimId, String question, Instant occurredAt) implements ClaimEvent {}

    record InformationSupplied(ClaimId claimId, String response, Instant occurredAt) implements ClaimEvent {}

    record ReserveAdjusted(ClaimId claimId, Money previousReserve, Money newReserve,
                           Instant occurredAt) implements ClaimEvent {}

    record ClaimApproved(ClaimId claimId, Money settlementAmount, Instant occurredAt) implements ClaimEvent {}

    record ClaimRejected(ClaimId claimId, ClaimStatus rejectedFrom, String reason,
                         Instant occurredAt) implements ClaimEvent {}

    record ClaimSettled(ClaimId claimId, Money settlementAmount, Instant occurredAt) implements ClaimEvent {}
}
