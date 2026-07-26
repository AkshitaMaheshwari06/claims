package com.chubb.claims.application;

import com.chubb.claims.domain.ClaimId;

/** No claim with this id exists. Mapped to HTTP 404. */
public class ClaimNotFoundException extends RuntimeException {
    public ClaimNotFoundException(ClaimId id) {
        super("claim not found: " + id);
    }
}
