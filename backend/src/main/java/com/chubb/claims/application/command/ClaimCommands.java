package com.chubb.claims.application.command;

import com.chubb.claims.domain.ClaimType;
import com.chubb.claims.domain.IncidentDetails;
import com.chubb.claims.domain.Money;

/**
 * Inputs to the application service, one record per use case.
 *
 * <p>Grouped in a single file because they are small, cohesive, and always read together;
 * eight one-line files would add navigation cost without adding clarity.
 */
public final class ClaimCommands {

    private ClaimCommands() {
    }

    public record SubmitClaim(String policyNumber, String claimantId, ClaimType type,
                              IncidentDetails incident, String idempotencyKey) {}

    public record TriageClaim(String claimId, Money openingReserve) {}

    public record AssignClaim(String claimId, String officerId) {}

    public record RequestInformation(String claimId, String question) {}

    public record SupplyInformation(String claimId, String claimantId, String response) {}

    public record AdjustReserve(String claimId, Money newReserve) {}

    public record ApproveClaim(String claimId, Money settlementAmount) {}

    public record RejectClaim(String claimId, String reason) {}
}
