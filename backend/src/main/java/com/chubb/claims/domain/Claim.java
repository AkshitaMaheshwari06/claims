package com.chubb.claims.domain;

import com.chubb.claims.domain.event.ClaimEvent;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The claim aggregate: the single place where the rules of the claims lifecycle live.
 *
 * <p>Design notes for the walkthrough:
 * <ul>
 *   <li><b>No framework annotations.</b> This class has zero Spring or JPA imports, so the
 *       business rules can be unit tested in milliseconds with no container. Persistence
 *       mapping is the adapter's problem ({@code ClaimEntity}).</li>
 *   <li><b>Transitions go through {@link #transitionTo}.</b> Every state change is validated
 *       against {@link ClaimStatus}'s table, so an illegal move is impossible to express
 *       rather than merely discouraged.</li>
 *   <li><b>Events are collected, not published.</b> The aggregate records what happened; the
 *       application service drains {@link #drainPendingEvents()} inside the same transaction
 *       that saves the claim. That is what makes the transactional outbox work.</li>
 *   <li><b>{@link Clock} is injected.</b> Time is an input, not an ambient global, so
 *       "reserve released after 30 days" style rules stay testable.</li>
 * </ul>
 */
public class Claim {

    private final ClaimId id;
    private final String policyNumber;
    private final String claimantId;
    private final ClaimType type;
    private final IncidentDetails incident;
    private final Instant submittedAt;

    private ClaimStatus status;
    private Money reserve;
    private Money settlementAmount;
    private String assignedOfficerId;
    private String outcomeReason;
    private String outstandingQuestion;
    private Instant lastUpdatedAt;

    private final List<ClaimEvent> pendingEvents = new ArrayList<>();

    private Claim(ClaimId id, String policyNumber, String claimantId, ClaimType type,
                  IncidentDetails incident, Instant submittedAt, ClaimStatus status, Money reserve) {
        this.id = Objects.requireNonNull(id, "id");
        this.policyNumber = requireText(policyNumber, "policy number");
        this.claimantId = requireText(claimantId, "claimant id");
        this.type = Objects.requireNonNull(type, "claim type");
        this.incident = Objects.requireNonNull(incident, "incident details");
        this.submittedAt = Objects.requireNonNull(submittedAt, "submittedAt");
        this.status = Objects.requireNonNull(status, "status");
        this.reserve = Objects.requireNonNull(reserve, "reserve");
        this.lastUpdatedAt = submittedAt;
    }

    // ---------------------------------------------------------------- creation

    /**
     * Lodge a new claim. The opening reserve is zero: we have not yet validated the policy,
     * so booking the claimant's own loss estimate as liability would overstate exposure on
     * the manager dashboard from the moment of submission.
     */
    public static Claim submit(ClaimId id, String policyNumber, String claimantId, ClaimType type,
                               IncidentDetails incident, Clock clock) {
        Objects.requireNonNull(clock, "clock");
        Objects.requireNonNull(incident, "incident details");
        Instant now = clock.instant();
        incident.requireNotInFuture(LocalDate.ofInstant(now, ZoneOffset.UTC));

        Money zeroReserve = Money.zero(incident.estimatedLoss().currency());
        Claim claim = new Claim(id, policyNumber, claimantId, type, incident, now,
                ClaimStatus.SUBMITTED, zeroReserve);
        claim.record(new ClaimEvent.ClaimSubmitted(id, claim.policyNumber, claim.claimantId,
                incident.estimatedLoss(), now));
        return claim;
    }

    /** Rebuild an existing claim from storage. No events are raised: nothing new has happened. */
    public static Claim rehydrate(ClaimId id, String policyNumber, String claimantId, ClaimType type,
                                  IncidentDetails incident, Instant submittedAt, ClaimStatus status,
                                  Money reserve, Money settlementAmount, String assignedOfficerId,
                                  String outcomeReason, String outstandingQuestion, Instant lastUpdatedAt) {
        Claim claim = new Claim(id, policyNumber, claimantId, type, incident, submittedAt, status, reserve);
        claim.settlementAmount = settlementAmount;
        claim.assignedOfficerId = assignedOfficerId;
        claim.outcomeReason = outcomeReason;
        claim.outstandingQuestion = outstandingQuestion;
        claim.lastUpdatedAt = lastUpdatedAt == null ? submittedAt : lastUpdatedAt;
        return claim;
    }

    // ------------------------------------------------------------- transitions

    /** Policy validated. Book an opening reserve so exposure reporting becomes meaningful. */
    public void triage(Money openingReserve, Clock clock) {
        Objects.requireNonNull(openingReserve, "opening reserve");
        requireSameCurrency(openingReserve);
        transitionTo(ClaimStatus.TRIAGED, clock);
        this.reserve = openingReserve;
        record(new ClaimEvent.ClaimTriaged(id, openingReserve, lastUpdatedAt));
    }

    public void assignTo(String officerId, Clock clock) {
        String officer = requireText(officerId, "officer id");
        transitionTo(ClaimStatus.ASSIGNED, clock);
        this.assignedOfficerId = officer;
        record(new ClaimEvent.ClaimAssigned(id, officer, lastUpdatedAt));
    }

    public void beginAssessment(Clock clock) {
        transitionTo(ClaimStatus.UNDER_ASSESSMENT, clock);
        record(new ClaimEvent.AssessmentStarted(id, assignedOfficerId, lastUpdatedAt));
    }

    /** Park the claim on the claimant. Only one question may be outstanding at a time. */
    public void requestInformation(String question, Clock clock) {
        String text = requireText(question, "information request");
        transitionTo(ClaimStatus.INFO_REQUESTED, clock);
        this.outstandingQuestion = text;
        record(new ClaimEvent.InformationRequested(id, text, lastUpdatedAt));
    }

    public void supplyInformation(String response, Clock clock) {
        String text = requireText(response, "information response");
        transitionTo(ClaimStatus.UNDER_ASSESSMENT, clock);
        this.outstandingQuestion = null;
        record(new ClaimEvent.InformationSupplied(id, text, lastUpdatedAt));
    }

    /**
     * Adjust the reserve while the claim is open. Reserves move as an officer learns more;
     * once the claim is terminal the number is history and must not be rewritten.
     */
    public void adjustReserve(Money newReserve, Clock clock) {
        Objects.requireNonNull(newReserve, "new reserve");
        requireSameCurrency(newReserve);
        if (status.isTerminal()) {
            throw new InvalidClaimTransitionException(status, status);
        }
        Money previous = this.reserve;
        this.reserve = newReserve;
        touch(clock);
        record(new ClaimEvent.ReserveAdjusted(id, previous, newReserve, lastUpdatedAt));
    }

    /**
     * Accept liability. If the agreed settlement exceeds the standing reserve the reserve is
     * raised to match before approval, so outstanding exposure never understates what we owe.
     */
    public void approve(Money agreedSettlement, Clock clock) {
        Objects.requireNonNull(agreedSettlement, "settlement amount");
        requireSameCurrency(agreedSettlement);
        if (!agreedSettlement.isPositive()) {
            throw new IllegalArgumentException("approved settlement must be greater than zero");
        }
        if (agreedSettlement.isGreaterThan(reserve)) {
            adjustReserve(agreedSettlement, clock);
        }
        transitionTo(ClaimStatus.APPROVED, clock);
        this.settlementAmount = agreedSettlement;
        record(new ClaimEvent.ClaimApproved(id, agreedSettlement, lastUpdatedAt));
    }

    /** Decline liability. A reason is mandatory: it is what the claimant is told and what we audit. */
    public void reject(String reason, Clock clock) {
        String text = requireText(reason, "rejection reason");
        ClaimStatus from = status;
        transitionTo(ClaimStatus.REJECTED, clock);
        this.outcomeReason = text;
        this.outstandingQuestion = null;
        this.reserve = Money.zero(reserve.currency());
        record(new ClaimEvent.ClaimRejected(id, from, text, lastUpdatedAt));
    }

    /** Payment made. Exposure is released because the liability is now discharged. */
    public void settle(Clock clock) {
        transitionTo(ClaimStatus.SETTLED, clock);
        this.reserve = Money.zero(reserve.currency());
        record(new ClaimEvent.ClaimSettled(id, settlementAmount, lastUpdatedAt));
    }

    // ------------------------------------------------------------------ queries

    /**
     * Money we currently expect to pay on this claim. Terminal claims contribute nothing:
     * a settled claim has been paid and a rejected claim will not be.
     */
    public Money outstandingExposure() {
        return status.isTerminal() ? Money.zero(reserve.currency()) : reserve;
    }

    /** True when the claim is waiting on us rather than on the claimant. */
    public boolean isAwaitingInsurerAction() {
        return !status.isTerminal() && status != ClaimStatus.INFO_REQUESTED;
    }

    public ClaimId id() { return id; }
    public String policyNumber() { return policyNumber; }
    public String claimantId() { return claimantId; }
    public ClaimType type() { return type; }
    public IncidentDetails incident() { return incident; }
    public Instant submittedAt() { return submittedAt; }
    public ClaimStatus status() { return status; }
    public Money reserve() { return reserve; }
    public Instant lastUpdatedAt() { return lastUpdatedAt; }
    public Optional<Money> settlementAmount() { return Optional.ofNullable(settlementAmount); }
    public Optional<String> assignedOfficerId() { return Optional.ofNullable(assignedOfficerId); }
    public Optional<String> outcomeReason() { return Optional.ofNullable(outcomeReason); }
    public Optional<String> outstandingQuestion() { return Optional.ofNullable(outstandingQuestion); }

    /** Returns and clears the events raised since load. Called once, inside the write transaction. */
    public List<ClaimEvent> drainPendingEvents() {
        List<ClaimEvent> drained = List.copyOf(pendingEvents);
        pendingEvents.clear();
        return drained;
    }

    public List<ClaimEvent> pendingEvents() {
        return Collections.unmodifiableList(pendingEvents);
    }

    // ------------------------------------------------------------------ internals

    private void transitionTo(ClaimStatus target, Clock clock) {
        if (!status.canTransitionTo(target)) {
            throw new InvalidClaimTransitionException(status, target);
        }
        this.status = target;
        touch(clock);
    }

    private void touch(Clock clock) {
        this.lastUpdatedAt = Objects.requireNonNull(clock, "clock").instant();
    }

    private void record(ClaimEvent event) {
        pendingEvents.add(event);
    }

    private void requireSameCurrency(Money candidate) {
        if (!candidate.currency().equals(reserve.currency())) {
            throw new IllegalArgumentException(
                    "amount currency %s does not match claim currency %s"
                            .formatted(candidate.currency(), reserve.currency()));
        }
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value.strip();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Claim other && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
