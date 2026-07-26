package com.chubb.claims.domain;

/**
 * Thrown when a caller attempts a lifecycle transition the claim does not permit,
 * e.g. settling a claim that was never approved. Mapped to HTTP 409 at the web edge.
 */
public class InvalidClaimTransitionException extends RuntimeException {

    private final ClaimStatus from;
    private final ClaimStatus to;

    public InvalidClaimTransitionException(ClaimStatus from, ClaimStatus to) {
        super("cannot move claim from %s to %s".formatted(from, to));
        this.from = from;
        this.to = to;
    }

    public ClaimStatus from() {
        return from;
    }

    public ClaimStatus to() {
        return to;
    }
}
