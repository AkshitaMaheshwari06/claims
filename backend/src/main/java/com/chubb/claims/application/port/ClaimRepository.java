package com.chubb.claims.application.port;

import com.chubb.claims.domain.Claim;
import com.chubb.claims.domain.ClaimId;

import java.util.List;
import java.util.Optional;

/**
 * Outbound port for claim storage. Declared in the application layer and implemented in the
 * persistence adapter, so the direction of the dependency points inwards: the core knows
 * nothing about JPA, and the tests substitute an in-memory list.
 */
public interface ClaimRepository {

    Claim save(Claim claim);

    Optional<Claim> findById(ClaimId id);

    /** Claimant's own claims, newest first. Backs the "track my claim" screen. */
    List<Claim> findByClaimantId(String claimantId);

    /** Triaged but not yet owned by anyone. This is the team's shared intake queue. */
    List<Claim> findUnassignedQueue();

    /** One officer's active workload. */
    List<Claim> findByAssignedOfficerId(String officerId);

    /** Every non-terminal claim. Backs exposure and workload reporting. */
    List<Claim> findAllOpen();
}
