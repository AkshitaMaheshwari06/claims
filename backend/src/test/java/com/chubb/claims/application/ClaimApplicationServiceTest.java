package com.chubb.claims.application;

import com.chubb.claims.application.command.ClaimCommands;
import com.chubb.claims.domain.Claim;
import com.chubb.claims.domain.ClaimId;
import com.chubb.claims.domain.ClaimStatus;
import com.chubb.claims.domain.ClaimType;
import com.chubb.claims.domain.InvalidClaimTransitionException;
import com.chubb.claims.support.ClaimFixtures;
import com.chubb.claims.support.InMemoryClaimRepository;
import com.chubb.claims.support.InMemoryIdempotencyStore;
import com.chubb.claims.support.RecordingEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static com.chubb.claims.support.ClaimFixtures.CLAIMANT_ID;
import static com.chubb.claims.support.ClaimFixtures.FIXED_CLOCK;
import static com.chubb.claims.support.ClaimFixtures.OFFICER_ID;
import static com.chubb.claims.support.ClaimFixtures.anIncident;
import static com.chubb.claims.support.ClaimFixtures.aud;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Orchestration tests: does the service load, mutate, save and publish in the right order, and
 * does it enforce the access rules that the aggregate has no way to know about?
 *
 * <p>Wired by hand with fakes rather than {@code @SpringBootTest}. The service is a plain
 * constructor-injected class, so a container adds several seconds per run and tests nothing
 * these do not.
 */
@DisplayName("ClaimApplicationService")
class ClaimApplicationServiceTest {

    private InMemoryClaimRepository claims;
    private RecordingEventPublisher events;
    private InMemoryIdempotencyStore idempotency;
    private ClaimApplicationService service;

    @BeforeEach
    void setUp() {
        claims = new InMemoryClaimRepository();
        events = new RecordingEventPublisher();
        idempotency = new InMemoryIdempotencyStore();
        service = new ClaimApplicationService(claims, events, idempotency, FIXED_CLOCK);
    }

    private ClaimId submitClaim(String idempotencyKey) {
        return service.submitClaim(new ClaimCommands.SubmitClaim(
                "MOT-100234", CLAIMANT_ID, ClaimType.MOTOR, anIncident(), idempotencyKey));
    }

    @Nested
    @DisplayName("submission")
    class Submission {

        @Test
        @DisplayName("persists the claim and publishes its events")
        void persistsAndPublishes() {
            ClaimId id = submitClaim("key-1");

            assertThat(claims.findById(id)).isPresent();
            assertThat(events.publishedTypes()).hasSize(1);
        }

        @Test
        @DisplayName("a repeated idempotency key returns the original claim without creating another")
        void isIdempotent() {
            ClaimId first = submitClaim("key-1");
            events.clear();

            ClaimId second = submitClaim("key-1");

            // A mobile client retrying on a flaky connection must not create a second claim.
            assertThat(second).isEqualTo(first);
            assertThat(claims.size()).isEqualTo(1);
            assertThat(events.published()).isEmpty();
        }

        @Test
        @DisplayName("different idempotency keys create different claims")
        void distinctKeysCreateDistinctClaims() {
            assertThat(submitClaim("key-1")).isNotEqualTo(submitClaim("key-2"));
            assertThat(claims.size()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("lifecycle actions")
    class Lifecycle {

        private String claimId;

        @BeforeEach
        void submitAndTriage() {
            claimId = submitClaim("key-1").toString();
            service.triage(new ClaimCommands.TriageClaim(claimId, aud("9000.00")));
            events.clear();
        }

        @Test
        @DisplayName("assignment records the owning officer")
        void assigns() {
            service.assign(new ClaimCommands.AssignClaim(claimId, OFFICER_ID));

            assertThat(service.getById(claimId).assignedOfficerId()).contains(OFFICER_ID);
            assertThat(events.publishedTypes()).singleElement()
                    .satisfies(type -> assertThat(type.getSimpleName()).isEqualTo("ClaimAssigned"));
        }

        @Test
        @DisplayName("the full path through to settlement saves state at each step")
        void runsThroughToSettlement() {
            service.assign(new ClaimCommands.AssignClaim(claimId, OFFICER_ID));
            service.beginAssessment(claimId);
            service.approve(new ClaimCommands.ApproveClaim(claimId, aud("7500.00")));
            service.settle(claimId);

            Claim settled = service.getById(claimId);
            assertThat(settled.status()).isEqualTo(ClaimStatus.SETTLED);
            assertThat(settled.settlementAmount()).contains(aud("7500.00"));
        }

        @Test
        @DisplayName("an illegal transition propagates and changes nothing")
        void illegalTransitionLeavesClaimUntouched() {
            assertThatThrownBy(() -> service.settle(claimId))
                    .isInstanceOf(InvalidClaimTransitionException.class);

            assertThat(service.getById(claimId).status()).isEqualTo(ClaimStatus.TRIAGED);
            assertThat(events.published()).isEmpty();
        }

        @Test
        @DisplayName("acting on an unknown claim is a not-found, not a null pointer")
        void unknownClaimIsNotFound() {
            String missing = ClaimId.newId().toString();

            assertThatThrownBy(() -> service.beginAssessment(missing))
                    .isInstanceOf(ClaimNotFoundException.class);
        }

        @Test
        @DisplayName("reserve adjustments are published for the reporting side")
        void publishesReserveAdjustments() {
            service.adjustReserve(new ClaimCommands.AdjustReserve(claimId, aud("14000.00")));

            assertThat(service.getById(claimId).reserve()).isEqualTo(aud("14000.00"));
            assertThat(events.publishedTypes()).singleElement()
                    .satisfies(type -> assertThat(type.getSimpleName()).isEqualTo("ReserveAdjusted"));
        }

        @Test
        @DisplayName("rejection is recorded with its reason")
        void rejects() {
            service.reject(new ClaimCommands.RejectClaim(claimId, "Policy lapsed before the incident."));

            Claim rejected = service.getById(claimId);
            assertThat(rejected.status()).isEqualTo(ClaimStatus.REJECTED);
            assertThat(rejected.outcomeReason()).contains("Policy lapsed before the incident.");
        }
    }

    @Nested
    @DisplayName("claimant access control")
    class AccessControl {

        private String claimId;

        @BeforeEach
        void submitAndPark() {
            claimId = submitClaim("key-1").toString();
            service.triage(new ClaimCommands.TriageClaim(claimId, aud("9000.00")));
            service.assign(new ClaimCommands.AssignClaim(claimId, OFFICER_ID));
            service.beginAssessment(claimId);
            service.requestInformation(new ClaimCommands.RequestInformation(claimId, "Quote please."));
            events.clear();
        }

        @Test
        @DisplayName("the owning claimant can read their claim")
        void ownerCanRead() {
            assertThat(service.getForClaimant(claimId, CLAIMANT_ID).id().toString()).isEqualTo(claimId);
        }

        @Test
        @DisplayName("another claimant cannot read it")
        void strangerCannotRead() {
            assertThatThrownBy(() -> service.getForClaimant(claimId, "claimant-someone-else"))
                    .isInstanceOf(ClaimAccessDeniedException.class);
        }

        @Test
        @DisplayName("another claimant cannot answer the outstanding question")
        void strangerCannotSupplyInformation() {
            assertThatThrownBy(() -> service.supplyInformation(
                    new ClaimCommands.SupplyInformation(claimId, "claimant-someone-else", "Here you go.")))
                    .isInstanceOf(ClaimAccessDeniedException.class);

            // And nothing leaked out to the event stream either.
            assertThat(events.published()).isEmpty();
        }

        @Test
        @DisplayName("the owner's response returns the claim to assessment")
        void ownerCanSupplyInformation() {
            service.supplyInformation(
                    new ClaimCommands.SupplyInformation(claimId, CLAIMANT_ID, "Quote attached."));

            assertThat(service.getById(claimId).status()).isEqualTo(ClaimStatus.UNDER_ASSESSMENT);
        }
    }

    @Nested
    @DisplayName("queues and lists")
    class Queries {

        @Test
        @DisplayName("a claimant sees only their own claims")
        void claimantSeesOwnClaims() {
            submitClaim("key-1");
            service.submitClaim(new ClaimCommands.SubmitClaim(
                    "MOT-999", "claimant-other", ClaimType.MOTOR, anIncident(), "key-2"));

            assertThat(service.listForClaimant(CLAIMANT_ID)).hasSize(1);
        }

        @Test
        @DisplayName("the intake queue holds unowned claims and loses them once assigned")
        void intakeQueueDrainsOnAssignment() {
            String claimId = submitClaim("key-1").toString();
            service.triage(new ClaimCommands.TriageClaim(claimId, aud("9000.00")));
            assertThat(service.listIntakeQueue()).hasSize(1);

            service.assign(new ClaimCommands.AssignClaim(claimId, OFFICER_ID));

            assertThat(service.listIntakeQueue()).isEmpty();
            assertThat(service.listWorkloadFor(OFFICER_ID)).hasSize(1);
        }

        @Test
        @DisplayName("a settled claim leaves the officer's workload")
        void settledClaimsLeaveWorkload() {
            String claimId = submitClaim("key-1").toString();
            service.triage(new ClaimCommands.TriageClaim(claimId, aud("9000.00")));
            service.assign(new ClaimCommands.AssignClaim(claimId, OFFICER_ID));
            service.beginAssessment(claimId);
            service.approve(new ClaimCommands.ApproveClaim(claimId, aud("7500.00")));
            service.settle(claimId);

            assertThat(service.listWorkloadFor(OFFICER_ID)).isEmpty();
        }
    }

    @Test
    @DisplayName("uses the injected clock rather than wall time")
    void usesInjectedClock() {
        ClaimId id = submitClaim("key-1");

        assertThat(service.getById(id.toString()).submittedAt()).isEqualTo(ClaimFixtures.NOW);
    }

    @Nested
    @DisplayName("event publication")
    class EventPublication {

        @Test
        @DisplayName("publishes every lifecycle event even though the repository returns a copy")
        void publishesEventsEvenWhenTheRepositoryReturnsACopy() {
            String claimId = submitClaim("key-1").toString();
            service.triage(new ClaimCommands.TriageClaim(claimId, aud("9000.00")));
            service.assign(new ClaimCommands.AssignClaim(claimId, OFFICER_ID));
            service.beginAssessment(claimId);
            service.requestInformation(
                    new ClaimCommands.RequestInformation(claimId, "Please send the repair quote."));
            service.supplyInformation(
                    new ClaimCommands.SupplyInformation(claimId, CLAIMANT_ID, "Quote attached."));
            service.approve(new ClaimCommands.ApproveClaim(claimId, aud("7500.00")));
            service.settle(claimId);

            // Regression guard. The repository returns a rehydrated aggregate with no pending
            // events, exactly as the JPA adapter does. Draining from that return value instead of
            // from the mutated instance publishes nothing and reports no error: the claim saves,
            // the API returns 200, and the whole event stream vanishes. Downstream that means no
            // audit trail, no claimant notification, and an exposure projection that never moves.
            assertThat(events.publishedTypes())
                    .extracting(Class::getSimpleName)
                    .containsExactly(
                            "ClaimSubmitted",
                            "ClaimTriaged",
                            "ClaimAssigned",
                            "AssessmentStarted",
                            "InformationRequested",
                            "InformationSupplied",
                            "ClaimApproved",
                            "ClaimSettled");
        }

        @Test
        @DisplayName("drains the aggregate, so a second save publishes nothing twice")
        void drainsSoEventsArePublishedOnce() {
            String claimId = submitClaim("key-1").toString();
            events.clear();

            service.triage(new ClaimCommands.TriageClaim(claimId, aud("9000.00")));
            service.assign(new ClaimCommands.AssignClaim(claimId, OFFICER_ID));

            // Two actions, two events. If drain were a read rather than a take, the triage event
            // would be republished with the assignment and every consumer would see it twice.
            assertThat(events.publishedTypes()).hasSize(2);
        }
    }
}
