package com.chubb.claims.application.port;

import com.chubb.claims.domain.ClaimId;

import java.util.Optional;

/**
 * Remembers which client-supplied idempotency key produced which claim.
 *
 * <p>Claimants lodge claims from mobile on poor connections and will retry. Without this a
 * double-tap or a client-side retry creates two claims for one incident, which then has to be
 * merged by hand and shows up twice in exposure reporting.
 */
public interface IdempotencyStore {

    Optional<ClaimId> lookup(String idempotencyKey);

    void remember(String idempotencyKey, ClaimId claimId);
}
