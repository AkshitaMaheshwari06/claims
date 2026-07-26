package com.chubb.claims.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Maps a client-supplied idempotency key to the claim it created.
 *
 * <p>The key is the primary key, so a concurrent duplicate submission fails on the unique
 * constraint and rolls back rather than creating a second claim. {@code createdAt} exists so
 * the table can be aged out; keys are only useful for the retry window, not forever.
 */
@Entity
@Table(name = "idempotency_key")
public class IdempotencyKeyEntity {

    @Id
    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 100)
    private String key;

    @Column(name = "claim_id", nullable = false, updatable = false)
    private UUID claimId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected IdempotencyKeyEntity() {
        // required by JPA
    }

    IdempotencyKeyEntity(String key, UUID claimId, Instant createdAt) {
        this.key = key;
        this.claimId = claimId;
        this.createdAt = createdAt;
    }

    public String getKey() { return key; }
    public UUID getClaimId() { return claimId; }
    public Instant getCreatedAt() { return createdAt; }
}
