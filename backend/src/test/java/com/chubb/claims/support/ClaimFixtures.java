package com.chubb.claims.support;

import com.chubb.claims.domain.Claim;
import com.chubb.claims.domain.ClaimId;
import com.chubb.claims.domain.ClaimType;
import com.chubb.claims.domain.IncidentDetails;
import com.chubb.claims.domain.Money;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Test data builders.
 *
 * <p>Tests state only the facts they care about. A test about approval should not have to
 * invent a policy number, and if it does, the one detail that actually matters is buried in
 * six that do not.
 */
public final class ClaimFixtures {

    /** Frozen clock so every assertion about timestamps is deterministic. */
    public static final Instant NOW = Instant.parse("2026-03-15T10:00:00Z");
    public static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    public static final String CLAIMANT_ID = "claimant-anita";
    public static final String OFFICER_ID = "officer-dan";

    private ClaimFixtures() {
    }

    public static Money aud(String amount) {
        return Money.of(amount, "AUD");
    }

    public static IncidentDetails anIncident() {
        return new IncidentDetails(
                LocalDate.of(2026, 3, 10),
                "Rear-ended at a roundabout.",
                "Parramatta NSW",
                aud("8400.00"));
    }

    /** A freshly lodged claim, still SUBMITTED. */
    public static Claim aSubmittedClaim() {
        return Claim.submit(ClaimId.newId(), "MOT-100234", CLAIMANT_ID, ClaimType.MOTOR,
                anIncident(), FIXED_CLOCK);
    }

    /** Lodged and triaged with a 9,000 AUD opening reserve. */
    public static Claim aTriagedClaim() {
        Claim claim = aSubmittedClaim();
        claim.triage(aud("9000.00"), FIXED_CLOCK);
        return claim;
    }

    /** Owned by {@link #OFFICER_ID} and actively being assessed. */
    public static Claim aClaimUnderAssessment() {
        Claim claim = aTriagedClaim();
        claim.assignTo(OFFICER_ID, FIXED_CLOCK);
        claim.beginAssessment(FIXED_CLOCK);
        claim.drainPendingEvents();   // discard set-up noise so tests assert on what they trigger
        return claim;
    }
}
