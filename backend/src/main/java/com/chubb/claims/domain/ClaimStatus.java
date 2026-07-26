package com.chubb.claims.domain;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The claim lifecycle, expressed as an explicit transition table.
 *
 * <p>The table lives here rather than being scattered through service methods so that the
 * legal moves are readable in one place and testable without Spring. Adding a state is a
 * one-line change plus a test; the compiler and the tests then find every caller that cares.
 */
public enum ClaimStatus {

    /** Claimant has lodged the incident. Nobody has looked at it yet. */
    SUBMITTED,
    /** Triaged: validated against the policy and given an opening reserve. */
    TRIAGED,
    /** Owned by a named claims officer. */
    ASSIGNED,
    /** Officer is actively assessing. */
    UNDER_ASSESSMENT,
    /** Blocked pending information from the claimant. Clock is on the claimant, not us. */
    INFO_REQUESTED,
    /** Liability accepted, settlement amount agreed, payment not yet made. */
    APPROVED,
    /** Liability declined. Terminal. */
    REJECTED,
    /** Paid and closed. Terminal. */
    SETTLED;

    private static final Map<ClaimStatus, Set<ClaimStatus>> ALLOWED = new EnumMap<>(ClaimStatus.class);

    static {
        ALLOWED.put(SUBMITTED, EnumSet.of(TRIAGED, REJECTED));
        ALLOWED.put(TRIAGED, EnumSet.of(ASSIGNED, REJECTED));
        ALLOWED.put(ASSIGNED, EnumSet.of(UNDER_ASSESSMENT, REJECTED));
        ALLOWED.put(UNDER_ASSESSMENT, EnumSet.of(INFO_REQUESTED, APPROVED, REJECTED));
        ALLOWED.put(INFO_REQUESTED, EnumSet.of(UNDER_ASSESSMENT, REJECTED));
        ALLOWED.put(APPROVED, EnumSet.of(SETTLED));
        ALLOWED.put(REJECTED, EnumSet.noneOf(ClaimStatus.class));
        ALLOWED.put(SETTLED, EnumSet.noneOf(ClaimStatus.class));
    }

    /** True when no further transition is possible and the claim no longer carries exposure. */
    public boolean isTerminal() {
        return ALLOWED.get(this).isEmpty();
    }

    public boolean canTransitionTo(ClaimStatus target) {
        return ALLOWED.get(this).contains(target);
    }

    public Set<ClaimStatus> allowedTransitions() {
        return EnumSet.copyOf(ALLOWED.get(this));
    }

    /** True while the claim sits in a claims officer's active queue. */
    public boolean isOpenWithOfficer() {
        return this == ASSIGNED || this == UNDER_ASSESSMENT || this == INFO_REQUESTED;
    }
}
