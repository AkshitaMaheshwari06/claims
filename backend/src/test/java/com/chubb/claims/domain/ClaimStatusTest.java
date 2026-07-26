package com.chubb.claims.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards the transition table itself. These tests are cheap insurance against the most likely
 * future mistake: someone adds a lifecycle state and forgets to wire it into the table, or
 * quietly widens a transition that should not exist.
 */
@DisplayName("ClaimStatus")
class ClaimStatusTest {

    @ParameterizedTest
    @EnumSource(ClaimStatus.class)
    @DisplayName("every status has an entry in the transition table")
    void everyStatusIsMapped(ClaimStatus status) {
        // Would throw NPE if a new constant were added without a table entry.
        assertThat(status.allowedTransitions()).isNotNull();
    }

    @Test
    @DisplayName("exactly two states are terminal")
    void twoTerminalStates() {
        assertThat(Arrays.stream(ClaimStatus.values()).filter(ClaimStatus::isTerminal))
                .containsExactlyInAnyOrder(ClaimStatus.REJECTED, ClaimStatus.SETTLED);
    }

    @Test
    @DisplayName("every non-terminal state can still reach a decision")
    void noDeadEnds() {
        // A state that can be entered but never left would strand claims in the queue forever.
        for (ClaimStatus status : ClaimStatus.values()) {
            if (!status.isTerminal()) {
                assertThat(status.allowedTransitions())
                        .as("%s must have a way out", status)
                        .isNotEmpty();
            }
        }
    }

    @Test
    @DisplayName("a claim can be rejected from every non-terminal state except APPROVED")
    void rejectionIsAlwaysAvailableBeforeApproval() {
        // Once liability is accepted, walking it back is a reversal, not a rejection, and needs
        // its own process - so APPROVED deliberately only leads to SETTLED.
        assertThat(ClaimStatus.APPROVED.allowedTransitions()).containsExactly(ClaimStatus.SETTLED);
        assertThat(ClaimStatus.SUBMITTED.canTransitionTo(ClaimStatus.REJECTED)).isTrue();
        assertThat(ClaimStatus.UNDER_ASSESSMENT.canTransitionTo(ClaimStatus.REJECTED)).isTrue();
    }

    @Test
    @DisplayName("no status can transition to itself")
    void noSelfTransitions() {
        for (ClaimStatus status : ClaimStatus.values()) {
            assertThat(status.canTransitionTo(status))
                    .as("%s must not loop to itself", status)
                    .isFalse();
        }
    }

    @Test
    @DisplayName("the officer-owned states are the ones on someone's desk")
    void officerOwnedStates() {
        assertThat(Arrays.stream(ClaimStatus.values()).filter(ClaimStatus::isOpenWithOfficer))
                .containsExactlyInAnyOrder(ClaimStatus.ASSIGNED, ClaimStatus.UNDER_ASSESSMENT,
                        ClaimStatus.INFO_REQUESTED);
    }

    @Test
    @DisplayName("the returned transition set is a defensive copy")
    void transitionSetIsACopy() {
        var transitions = ClaimStatus.SUBMITTED.allowedTransitions();
        transitions.clear();

        assertThat(ClaimStatus.SUBMITTED.allowedTransitions()).isNotEmpty();
    }
}
