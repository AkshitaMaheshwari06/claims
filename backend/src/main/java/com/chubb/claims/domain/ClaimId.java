package com.chubb.claims.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Identity of a Claim. A dedicated type (rather than a bare UUID/String) makes it
 * impossible to pass a claimant id or policy number where a claim id is expected.
 */
public record ClaimId(UUID value) {

    public ClaimId {
        Objects.requireNonNull(value, "claim id must not be null");
    }

    public static ClaimId newId() {
        return new ClaimId(UUID.randomUUID());
    }

    public static ClaimId of(String raw) {
        return new ClaimId(UUID.fromString(raw));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
