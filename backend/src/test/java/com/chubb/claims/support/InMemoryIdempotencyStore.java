package com.chubb.claims.support;

import com.chubb.claims.application.port.IdempotencyStore;
import com.chubb.claims.domain.ClaimId;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Fake idempotency store backed by a map. */
public class InMemoryIdempotencyStore implements IdempotencyStore {

    private final Map<String, ClaimId> keys = new HashMap<>();

    @Override
    public Optional<ClaimId> lookup(String idempotencyKey) {
        return Optional.ofNullable(keys.get(idempotencyKey));
    }

    @Override
    public void remember(String idempotencyKey, ClaimId claimId) {
        keys.put(idempotencyKey, claimId);
    }
}
