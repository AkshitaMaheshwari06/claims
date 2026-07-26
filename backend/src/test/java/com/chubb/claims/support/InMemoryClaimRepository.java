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
 */
public class InMemoryClaimRepository implements ClaimRepository {

    private final Map<ClaimId, Claim> store = new LinkedHashMap<>();

    @Override
    public Claim save(Claim claim) {
        store.put(claim.id(), claim);
        return claim;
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
