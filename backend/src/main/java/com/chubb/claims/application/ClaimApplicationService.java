package com.chubb.claims.application;

import com.chubb.claims.application.command.ClaimCommands;
import com.chubb.claims.application.port.ClaimRepository;
import com.chubb.claims.application.port.DomainEventPublisher;
import com.chubb.claims.application.port.IdempotencyStore;
import com.chubb.claims.domain.Claim;
import com.chubb.claims.domain.ClaimId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

/**
 * Use-case orchestration for the claims lifecycle.
 *
 * <p>Every mutating method follows the same four steps: load the aggregate, ask it to do
 * something, save it, then drain and publish the events it recorded. The business rules
 * themselves live in {@link Claim} — this class deliberately contains no {@code if} statements
 * about claim state, because the moment lifecycle rules leak up here they stop being testable
 * without a container and start being duplicated per endpoint.
 */
@Service
public class ClaimApplicationService {

    private final ClaimRepository claims;
    private final DomainEventPublisher events;
    private final IdempotencyStore idempotencyStore;
    private final Clock clock;

    public ClaimApplicationService(ClaimRepository claims, DomainEventPublisher events,
                                   IdempotencyStore idempotencyStore, Clock clock) {
        this.claims = claims;
        this.events = events;
        this.idempotencyStore = idempotencyStore;
        this.clock = clock;
    }

    /**
     * Lodge a claim. Replaying the same idempotency key returns the original claim id and
     * creates nothing, so a client retry is safe.
     */
    @Transactional
    public ClaimId submitClaim(ClaimCommands.SubmitClaim command) {
        Optional<ClaimId> alreadySubmitted = idempotencyStore.lookup(command.idempotencyKey());
        if (alreadySubmitted.isPresent()) {
            return alreadySubmitted.get();
        }
        Claim claim = Claim.submit(ClaimId.newId(), command.policyNumber(), command.claimantId(),
                command.type(), command.incident(), clock);
        Claim saved = claims.save(claim);
        idempotencyStore.remember(command.idempotencyKey(), saved.id());
        // Drain from `claim`, not from `saved`. The repository returns a freshly rehydrated
        // aggregate whose pending-event list is empty by construction, so publishing from the
        // return value silently publishes nothing. See publishFrom below.
        publishFrom(claim);
        return saved.id();
    }

    @Transactional
    public void triage(ClaimCommands.TriageClaim command) {
        mutate(command.claimId(), claim -> claim.triage(command.openingReserve(), clock));
    }

    @Transactional
    public void assign(ClaimCommands.AssignClaim command) {
        mutate(command.claimId(), claim -> claim.assignTo(command.officerId(), clock));
    }

    @Transactional
    public void beginAssessment(String claimId) {
        mutate(claimId, claim -> claim.beginAssessment(clock));
    }

    @Transactional
    public void requestInformation(ClaimCommands.RequestInformation command) {
        mutate(command.claimId(), claim -> claim.requestInformation(command.question(), clock));
    }

    /** Claimant-facing, so ownership is checked before the claim is touched. */
    @Transactional
    public void supplyInformation(ClaimCommands.SupplyInformation command) {
        ClaimId id = ClaimId.of(command.claimId());
        Claim claim = loadOwnedBy(id, command.claimantId());
        claim.supplyInformation(command.response(), clock);
        claims.save(claim);
        publishFrom(claim);
    }

    @Transactional
    public void adjustReserve(ClaimCommands.AdjustReserve command) {
        mutate(command.claimId(), claim -> claim.adjustReserve(command.newReserve(), clock));
    }

    @Transactional
    public void approve(ClaimCommands.ApproveClaim command) {
        mutate(command.claimId(), claim -> claim.approve(command.settlementAmount(), clock));
    }

    @Transactional
    public void reject(ClaimCommands.RejectClaim command) {
        mutate(command.claimId(), claim -> claim.reject(command.reason(), clock));
    }

    @Transactional
    public void settle(String claimId) {
        mutate(claimId, claim -> claim.settle(clock));
    }

    // ------------------------------------------------------------------- reads

    @Transactional(readOnly = true)
    public Claim getById(String claimId) {
        ClaimId id = ClaimId.of(claimId);
        return claims.findById(id).orElseThrow(() -> new ClaimNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public Claim getForClaimant(String claimId, String claimantId) {
        return loadOwnedBy(ClaimId.of(claimId), claimantId);
    }

    @Transactional(readOnly = true)
    public List<Claim> listForClaimant(String claimantId) {
        return claims.findByClaimantId(claimantId);
    }

    @Transactional(readOnly = true)
    public List<Claim> listIntakeQueue() {
        return claims.findUnassignedQueue();
    }

    @Transactional(readOnly = true)
    public List<Claim> listWorkloadFor(String officerId) {
        return claims.findByAssignedOfficerId(officerId);
    }

    // --------------------------------------------------------------- internals

    private void mutate(String claimId, java.util.function.Consumer<Claim> change) {
        ClaimId id = ClaimId.of(claimId);
        Claim claim = claims.findById(id).orElseThrow(() -> new ClaimNotFoundException(id));
        change.accept(claim);
        claims.save(claim);
        publishFrom(claim);
    }

    private Claim loadOwnedBy(ClaimId id, String claimantId) {
        Claim claim = claims.findById(id).orElseThrow(() -> new ClaimNotFoundException(id));
        if (!claim.claimantId().equals(claimantId)) {
            throw new ClaimAccessDeniedException(id, claimantId);
        }
        return claim;
    }

    /**
     * Drains and publishes the events recorded on the aggregate instance that was mutated.
     *
     * <p>This must be the instance the caller mutated, never the value returned by
     * {@code claims.save(...)}. The persistence adapter maps the aggregate onto a managed entity
     * and rebuilds a fresh aggregate from it, and rehydration deliberately starts with no pending
     * events — a claim loaded from the database has not just had anything happen to it. Draining
     * the returned copy therefore yields an empty list and the outbox stays empty, with no error
     * anywhere: the claim saves, the API returns 200, and the entire event stream silently
     * disappears. {@code ClaimApplicationServiceTest.publishesEventsEvenWhenTheRepositoryReturnsACopy}
     * pins this behaviour.
     */
    private void publishFrom(Claim claim) {
        events.publish(claim.drainPendingEvents());
    }
}
