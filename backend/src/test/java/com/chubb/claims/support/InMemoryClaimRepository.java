package com.chubb.claims.support;

import com.chubb.claims.application.port.ClaimRepository;
import com.chubb.claims.domain.Claim;
import com.chubb.claims.domain.ClaimId;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Hand-rolled fake for the repository port.
 *
 * <p>Preferred to a Mockito mock for the application-service tests. A mock would let a test
 * pass while the service saves nothing, because a stubbed {@code save} returns whatever it was
 * told to; this fake actually stores, so "save then read back" is a real assertion. It is about
 * forty lines, which is a fair price for tests that mean something.
 *
 * <p><strong>{@code save} deliberately returns a rehydrated copy, not the instance it was given.</strong>
 * That is what the JPA adapter does — it maps the aggregate onto a managed entity and rebuilds a
 * fresh aggregate from it — and a fake that returns the same instance is not faithful to the port.
 * The difference is not cosmetic: an unfaithful fake once let a real defect through, where the
 * service drained events from the return value of {@code save} and published nothing at all.
 * A fake that lies about the contract is worse than no fake, because it lies convincingly.
 */
public class InMemoryClaimRepository implements ClaimRepository {

    private final Map<ClaimId, Claim> store = new LinkedHashMap<>();

    @Override
    public Claim save(Claim claim) {
        store.put(claim.id(), claim);
        return rehydratedCopy(claim);
    }

    /**
     * Mirrors what the JPA adapter returns: the same state, reloaded, with no pending events -
     * because a claim read back from storage has not just had anything happen to it.
     */
    private Claim rehydratedCopy(Claim claim) {
        return Claim.rehydrate(
                claim.id(), claim.policyNumber(), claim.claimantId(), claim.type(),
                claim.incident(), claim.submittedAt(), claim.status(), claim.reserve(),
                claim.settlementAmount().orElse(null),
                claim.assignedOfficerId().orElse(null),
                claim.outcomeReason().orElse(null),
                claim.outstandingQuestion().orElse(null),
                claim.lastUpdatedAt());
    }

    @Override
    public Optional<Claim> findById(ClaimId id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public List<Claim> findByClaimantId(String claimantId) {
        return store.values().stream()
                .filter(claim -> claim.claimantId().equals(claimantId))
                .sorted(Comparator.comparing(Claim::submittedAt).reversed())
                .toList();
    }

    @Override
    public List<Claim> findUnassignedQueue() {
        return store.values().stream()
                .filter(claim -> claim.assignedOfficerId().isEmpty())
                .filter(claim -> !claim.status().isTerminal())
                .sorted(Comparator.comparing(Claim::submittedAt))
                .toList();
    }

    @Override
    public List<Claim> findByAssignedOfficerId(String officerId) {
        return store.values().stream()
                .filter(claim -> claim.assignedOfficerId().filter(officerId::equals).isPresent())
                .filter(claim -> claim.status().isOpenWithOfficer())
                .toList();
    }

    @Override
    public List<Claim> findAllOpen() {
        return new ArrayList<>(store.values()).stream()
                .filter(claim -> !claim.status().isTerminal())
                .toList();
    }

    public int size() {
        return store.size();
    }
}
