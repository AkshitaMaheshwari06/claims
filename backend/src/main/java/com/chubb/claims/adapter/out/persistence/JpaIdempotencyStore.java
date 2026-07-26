package com.chubb.claims.adapter.out.persistence;

import com.chubb.claims.application.port.IdempotencyStore;
import com.chubb.claims.domain.ClaimId;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Optional;

/** Database-backed {@link IdempotencyStore}; shares the claim's transaction. */
@Component
public class JpaIdempotencyStore implements IdempotencyStore {

    private final IdempotencyKeyJpaRepository repository;
    private final Clock clock;

    JpaIdempotencyStore(IdempotencyKeyJpaRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public Optional<ClaimId> lookup(String idempotencyKey) {
        return repository.findById(idempotencyKey)
                .map(entity -> new ClaimId(entity.getClaimId()));
    }

    @Override
    public void remember(String idempotencyKey, ClaimId claimId) {
        repository.save(new IdempotencyKeyEntity(idempotencyKey, claimId.value(), clock.instant()));
    }
}
