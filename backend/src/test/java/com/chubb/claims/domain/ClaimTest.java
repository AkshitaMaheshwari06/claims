package com.chubb.claims.domain;

import com.chubb.claims.domain.event.ClaimEvent;
import com.chubb.claims.support.ClaimFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static com.chubb.claims.support.ClaimFixtures.FIXED_CLOCK;
import static com.chubb.claims.support.ClaimFixtures.OFFICER_ID;
import static com.chubb.claims.support.ClaimFixtures.aClaimUnderAssessment;
import static com.chubb.claims.support.ClaimFixtures.aSubmittedClaim;
import static com.chubb.claims.support.ClaimFixtures.aTriagedClaim;
import static com.chubb.claims.support.ClaimFixtures.anIncident;
import static com.chubb.claims.support.ClaimFixtures.aud;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The claim aggregate is where the business rules live, so this is the densest test class in
 * the codebase. It runs with no Spring context and no database: the whole file executes in
 * milliseconds, which is what makes a red-green-refactor loop on lifecycle rules practical.
 */
@DisplayName("Claim")
class ClaimTest {

    @Nested
    @DisplayName("when lodged")
    class Submission {

        @Test
        @DisplayName("starts in SUBMITTED with a zero reserve")
        void startsSubmittedWithZeroReserve() {
            Claim claim = aSubmittedClaim();

            assertThat(claim.status()).isEqualTo(ClaimStatus.SUBMITTED);
            // Not the claimant's estimate: we have not validated the policy, and booking their
            // number as liability would overstate exposure from the moment of submission.
            assertThat(claim.reserve()).isEqualTo(aud("0.00"));
            assertThat(claim.outstandingExposure()).isEqualTo(aud("0.00"));
        }

        @Test
        @DisplayName("records a ClaimSubmitted event")
        void recordsSubmissionEvent() {
            Claim claim = aSubmittedClaim();

            assertThat(claim.pendingEvents()).hasSize(1);
            assertThat(claim.pendingEvents().get(0)).isInstanceOf(ClaimEvent.ClaimSubmitted.class);
        }

        @Test
        @DisplayName("rejects an incident dated in the future")
        void rejectsFutureIncidentDate() {
            IncidentDetails future = new IncidentDetails(
                    LocalDate.of(2026, 3, 16), "Not yet happened.", "Sydney NSW", aud("100.00"));

            assertThatThrownBy(() -> Claim.submit(ClaimId.newId(), "MOT-1", "claimant-a",
                    ClaimType.MOTOR, future, FIXED_CLOCK))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("future");
        }

        @Test
        @DisplayName("rejects a blank policy number")
        void rejectsBlankPolicyNumber() {
            assertThatThrownBy(() -> Claim.submit(ClaimId.newId(), "  ", "claimant-a",
                    ClaimType.MOTOR, anIncident(), FIXED_CLOCK))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("policy number");
        }

        @Test
        @DisplayName("rejects a blank claimant id")
        void rejectsBlankClaimantId() {
            assertThatThrownBy(() -> Claim.submit(ClaimId.newId(), "MOT-1", "",
                    ClaimType.MOTOR, anIncident(), FIXED_CLOCK))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("claimant id");
        }
    }

    @Nested
    @DisplayName("through the happy path")
    class HappyPath {

        @Test
        @DisplayName("moves submitted -> triaged -> assigned -> assessing -> approved -> settled")
        void completesFullLifecycle() {
            Claim claim = aSubmittedClaim();

            claim.triage(aud("9000.00"), FIXED_CLOCK);
            assertThat(claim.status()).isEqualTo(ClaimStatus.TRIAGED);
            assertThat(claim.outstandingExposure()).isEqualTo(aud("9000.00"));

            claim.assignTo(OFFICER_ID, FIXED_CLOCK);
            assertThat(claim.status()).isEqualTo(ClaimStatus.ASSIGNED);
            assertThat(claim.assignedOfficerId()).contains(OFFICER_ID);

            claim.beginAssessment(FIXED_CLOCK);
            assertThat(claim.status()).isEqualTo(ClaimStatus.UNDER_ASSESSMENT);

            claim.approve(aud("7500.00"), FIXED_CLOCK);
            assertThat(claim.status()).isEqualTo(ClaimStatus.APPROVED);
            assertThat(claim.settlementAmount()).contains(aud("7500.00"));

            claim.settle(FIXED_CLOCK);
            assertThat(claim.status()).isEqualTo(ClaimStatus.SETTLED);
            // Paid, so it no longer counts against outstanding liability.
            assertThat(claim.outstandingExposure()).isEqualTo(aud("0.00"));
        }

        @Test
        @DisplayName("emits one event per lifecycle step, in order")
        void emitsEventsInOrder() {
            Claim claim = aSubmittedClaim();
            claim.triage(aud("9000.00"), FIXED_CLOCK);
            claim.assignTo(OFFICER_ID, FIXED_CLOCK);
            claim.beginAssessment(FIXED_CLOCK);
            claim.approve(aud("7500.00"), FIXED_CLOCK);
            claim.settle(FIXED_CLOCK);

            assertThat(claim.pendingEvents())
                    .extracting(event -> event.getClass().getSimpleName())
                    .containsExactly("ClaimSubmitted", "ClaimTriaged", "ClaimAssigned",
                            "AssessmentStarted", "ClaimApproved", "ClaimSettled");
        }
    }

    @Nested
    @DisplayName("when information is needed from the claimant")
    class InformationRequests {

        @Test
        @DisplayName("parks the claim and records the outstanding question")
        void parksClaimOnClaimant() {
            Claim claim = aClaimUnderAssessment();

            claim.requestInformation("Please send the repairer's quote.", FIXED_CLOCK);

            assertThat(claim.status()).isEqualTo(ClaimStatus.INFO_REQUESTED);
            assertThat(claim.outstandingQuestion()).contains("Please send the repairer's quote.");
            // Waiting on the claimant, so it should not count as work sitting on our desk.
            assertThat(claim.isAwaitingInsurerAction()).isFalse();
        }

        @Test
        @DisplayName("clears the question and returns to assessment when answered")
        void resumesAssessmentOnResponse() {
            Claim claim = aClaimUnderAssessment();
            claim.requestInformation("Quote please.", FIXED_CLOCK);

            claim.supplyInformation("Quote attached, $7,800.", FIXED_CLOCK);

            assertThat(claim.status()).isEqualTo(ClaimStatus.UNDER_ASSESSMENT);
            assertThat(claim.outstandingQuestion()).isEmpty();
            assertThat(claim.isAwaitingInsurerAction()).isTrue();
        }

        @Test
        @DisplayName("still counts towards outstanding exposure while parked")
        void keepsExposureWhileParked() {
            Claim claim = aClaimUnderAssessment();

            claim.requestInformation("Quote please.", FIXED_CLOCK);

            // We may still owe this money; waiting on paperwork does not reduce liability.
            assertThat(claim.outstandingExposure()).isEqualTo(aud("9000.00"));
        }

        @Test
        @DisplayName("refuses a blank question")
        void refusesBlankQuestion() {
            Claim claim = aClaimUnderAssessment();

            assertThatThrownBy(() -> claim.requestInformation("   ", FIXED_CLOCK))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("when reserves move")
    class Reserves {

        @Test
        @DisplayName("adjusting a reserve records the previous and new figures")
        void recordsReserveHistory() {
            Claim claim = aClaimUnderAssessment();

            claim.adjustReserve(aud("12000.00"), FIXED_CLOCK);

            assertThat(claim.reserve()).isEqualTo(aud("12000.00"));
            assertThat(claim.pendingEvents()).singleElement()
                    .isInstanceOfSatisfying(ClaimEvent.ReserveAdjusted.class, event -> {
                        assertThat(event.previousReserve()).isEqualTo(aud("9000.00"));
                        assertThat(event.newReserve()).isEqualTo(aud("12000.00"));
                    });
        }

        @Test
        @DisplayName("approving above the reserve raises the reserve first")
        void raisesReserveWhenSettlementExceedsIt() {
            Claim claim = aClaimUnderAssessment();

            claim.approve(aud("15000.00"), FIXED_CLOCK);

            // Otherwise exposure would report 9,000 for a claim we have agreed to pay 15,000 on.
            assertThat(claim.reserve()).isEqualTo(aud("15000.00"));
            assertThat(claim.pendingEvents())
                    .extracting(event -> event.getClass().getSimpleName())
                    .containsExactly("ReserveAdjusted", "ClaimApproved");
        }

        @Test
        @DisplayName("refuses to rewrite the reserve on a closed claim")
        void refusesReserveChangeOnTerminalClaim() {
            Claim claim = aClaimUnderAssessment();
            claim.reject("Damage predates the policy inception date.", FIXED_CLOCK);

            assertThatThrownBy(() -> claim.adjustReserve(aud("1000.00"), FIXED_CLOCK))
                    .isInstanceOf(InvalidClaimTransitionException.class);
        }

        @Test
        @DisplayName("refuses an amount in a different currency")
        void refusesCurrencyMismatch() {
            Claim claim = aClaimUnderAssessment();

            assertThatThrownBy(() -> claim.adjustReserve(Money.of("9000.00", "SGD"), FIXED_CLOCK))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("does not match");
        }
    }

    @Nested
    @DisplayName("when a decision is made")
    class Decisions {

        @Test
        @DisplayName("rejection releases the reserve and records the reason")
        void rejectionReleasesReserve() {
            Claim claim = aClaimUnderAssessment();

            claim.reject("Damage predates the policy inception date.", FIXED_CLOCK);

            assertThat(claim.status()).isEqualTo(ClaimStatus.REJECTED);
            assertThat(claim.outcomeReason()).contains("Damage predates the policy inception date.");
            assertThat(claim.outstandingExposure()).isEqualTo(aud("0.00"));
        }

        @Test
        @DisplayName("a claim can be rejected straight from submission")
        void rejectsAtIntake() {
            Claim claim = aSubmittedClaim();

            claim.reject("No active policy for this policy number.", FIXED_CLOCK);

            assertThat(claim.status()).isEqualTo(ClaimStatus.REJECTED);
        }

        @Test
        @DisplayName("rejection requires a reason")
        void rejectionRequiresReason() {
            Claim claim = aClaimUnderAssessment();

            // The reason is what the claimant is told and what a regulator reads back to us.
            assertThatThrownBy(() -> claim.reject("  ", FIXED_CLOCK))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("approval requires a settlement greater than zero")
        void approvalRequiresPositiveSettlement() {
            Claim claim = aClaimUnderAssessment();

            // A zero-value approval is a rejection wearing a disguise, and it would tell the
            // claimant they succeeded while paying them nothing.
            assertThatThrownBy(() -> claim.approve(aud("0.00"), FIXED_CLOCK))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("greater than zero");
        }
    }

    @Nested
    @DisplayName("when an illegal transition is attempted")
    class IllegalTransitions {

        @Test
        @DisplayName("cannot settle a claim that was never approved")
        void cannotSettleWithoutApproval() {
            Claim claim = aClaimUnderAssessment();

            assertThatThrownBy(() -> claim.settle(FIXED_CLOCK))
                    .isInstanceOf(InvalidClaimTransitionException.class)
                    .hasMessageContaining("UNDER_ASSESSMENT");
        }

        @Test
        @DisplayName("cannot assign a claim that has not been triaged")
        void cannotAssignBeforeTriage() {
            Claim claim = aSubmittedClaim();

            assertThatThrownBy(() -> claim.assignTo(OFFICER_ID, FIXED_CLOCK))
                    .isInstanceOf(InvalidClaimTransitionException.class);
        }

        @Test
        @DisplayName("cannot triage the same claim twice")
        void cannotTriageTwice() {
            Claim claim = aTriagedClaim();

            assertThatThrownBy(() -> claim.triage(aud("9000.00"), FIXED_CLOCK))
                    .isInstanceOf(InvalidClaimTransitionException.class);
        }

        @Test
        @DisplayName("cannot reopen a settled claim")
        void cannotReopenSettledClaim() {
            Claim claim = aClaimUnderAssessment();
            claim.approve(aud("7500.00"), FIXED_CLOCK);
            claim.settle(FIXED_CLOCK);

            assertThatThrownBy(() -> claim.beginAssessment(FIXED_CLOCK))
                    .isInstanceOf(InvalidClaimTransitionException.class);
        }

        @ParameterizedTest
        @EnumSource(value = ClaimStatus.class, names = {"REJECTED", "SETTLED"})
        @DisplayName("terminal states permit no further transitions")
        void terminalStatesArePermanent(ClaimStatus terminal) {
            assertThat(terminal.isTerminal()).isTrue();
            assertThat(terminal.allowedTransitions()).isEmpty();
        }
    }

    @Nested
    @DisplayName("event handling")
    class Events {

        @Test
        @DisplayName("draining returns the events once and then empties the buffer")
        void drainIsIdempotentAfterFirstCall() {
            Claim claim = aSubmittedClaim();

            assertThat(claim.drainPendingEvents()).hasSize(1);
            // Draining twice must not republish: the outbox would get duplicates.
            assertThat(claim.drainPendingEvents()).isEmpty();
        }

        @Test
        @DisplayName("events are keyed by claim id so one claim keeps one partition")
        void eventsArePartitionedByClaim() {
            Claim claim = aSubmittedClaim();

            assertThat(claim.pendingEvents().get(0).partitionKey())
                    .isEqualTo(claim.id().toString());
        }

        @Test
        @DisplayName("pendingEvents cannot be modified from outside the aggregate")
        void pendingEventsAreUnmodifiable() {
            Claim claim = aSubmittedClaim();

            assertThatThrownBy(() -> claim.pendingEvents().clear())
                    .isInstanceOf(UnsupportedOperationException.class);
        }
    }

    @Nested
    @DisplayName("time and identity")
    class TimeAndIdentity {

        @Test
        @DisplayName("lastUpdatedAt advances with each transition")
        void tracksLastUpdated() {
            Claim claim = aSubmittedClaim();
            Clock later = Clock.fixed(ClaimFixtures.NOW.plusSeconds(3600), ZoneOffset.UTC);

            claim.triage(aud("9000.00"), later);

            assertThat(claim.lastUpdatedAt()).isEqualTo(ClaimFixtures.NOW.plusSeconds(3600));
            assertThat(claim.submittedAt()).isEqualTo(ClaimFixtures.NOW);
        }

        @Test
        @DisplayName("two claims are the same claim when their ids match")
        void identityIsTheId() {
            Claim original = aSubmittedClaim();
            Claim reloaded = Claim.rehydrate(original.id(), original.policyNumber(),
                    original.claimantId(), original.type(), original.incident(),
                    original.submittedAt(), ClaimStatus.SETTLED, aud("0.00"), aud("7500.00"),
                    OFFICER_ID, null, null, ClaimFixtures.NOW);

            // Equality is by identity, not by state - a claim that moved on is still that claim.
            assertThat(reloaded).isEqualTo(original);
            assertThat(reloaded).hasSameHashCodeAs(original);
        }

        @Test
        @DisplayName("rehydration raises no events")
        void rehydrationIsSilent() {
            Claim original = aTriagedClaim();

            Claim reloaded = Claim.rehydrate(original.id(), original.policyNumber(),
                    original.claimantId(), original.type(), original.incident(),
                    original.submittedAt(), original.status(), original.reserve(),
                    null, null, null, null, original.lastUpdatedAt());

            // Loading a row is not something that happened to the claim.
            assertThat(reloaded.pendingEvents()).isEmpty();
        }
    }
}
