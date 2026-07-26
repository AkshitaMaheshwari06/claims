package com.chubb.claims.application;

import com.chubb.claims.domain.ClaimId;

/**
 * The caller is authenticated but this claim is not theirs. Mapped to HTTP 404 rather than
 * 403 at the web edge: telling an unrelated claimant that claim X exists is itself a leak.
 */
public class ClaimAccessDeniedException extends RuntimeException {
    public ClaimAccessDeniedException(ClaimId id, String claimantId) {
        super("claimant %s may not access claim %s".formatted(claimantId, id));
    }
}
