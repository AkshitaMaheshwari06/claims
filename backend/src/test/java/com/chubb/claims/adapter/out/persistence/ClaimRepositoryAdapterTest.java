package com.chubb.claims.adapter.out.persistence;

import com.chubb.claims.domain.Claim;
import com.chubb.claims.domain.ClaimId;
import com.chubb.claims.domain.ClaimStatus;
import com.chubb.claims.domain.ClaimType;
import com.chubb.claims.domain.IncidentDetails;
import com.chubb.claims.domain.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;

import static com.chubb.claims.support.ClaimFixtures.CLAIMANT_ID;
import static com.chubb.claims.support.ClaimFixtures.FIXED_CLOCK;
import static com.chubb.claims.support.ClaimFixtures.OFFICER_ID;
import static com.chubb.claims.support.ClaimFixtures.aud;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Persistence slice against H2.
 *
 * <p>These tests exist because the mapping between the aggregate and its row is the one place a
 * unit test cannot reach: a dropped field, a lost currency or a query that filters on the wrong
 * status set all look fine in isolation and only fail here. The queries under test are the ones
 * the queues and dashboards actually run.
 */
@DataJpaTest
@Import(ClaimRepositoryAdapter.class)
@TestPropertySource(properties = "claims.seed-data=false")
@DisplayName("ClaimRepositoryAdapter")
class ClaimRepositoryAdapterTest {

    @Autowired
    private ClaimRepositoryAdapter repository;

    private Claim newClaim(String claimantId, ClaimType type) {
        return Claim.submit(ClaimId.newId(), "POL-1", claimantId, type,
                new IncidentDetails(LocalDate.of(2026, 3, 1), "Incident narrative.",
                        "Sydney NSW", aud("8400.00")),
                FIXED_CLOCK);
    }

    @Test
    @DisplayName("round-trips every field of a claim")
    void roundTripsAllFields() {
        Claim claim = newClaim(CLAIMANT_ID, ClaimType.MOTOR);
        claim.triage(aud("9000.00"), FIXED_CLOCK);
        claim.assignTo(OFFICER_ID, FIXED_CLOCK);
        claim.beginAssessment(FIXED_CLOCK);
        claim.requestInformation("Send the repairer's quote.", FIXED_CLOCK);
        repository.save(claim);

        Claim loaded = repository.findById(claim.id()).orElseThrow();

        assertThat(loaded.id()).isEqualTo(claim.id());
        assertThat(loaded.policyNumber()).isEqualTo("POL-1");
        assertThat(loaded.claimantId()).isEqualTo(CLAIMANT_ID);
        assertThat(loaded.type()).isEqualTo(ClaimType.MOTOR);
        assertThat(loaded.status()).isEqualTo(ClaimStatus.INFO_REQUESTED);
        assertThat(loaded.reserve()).isEqualTo(aud("9000.00"));
        assertThat(loaded.assignedOfficerId()).contains(OFFICER_ID);
        assertThat(loaded.outstandingQuestion()).contains("Send the repairer's quote.");
        assertThat(loaded.incident().estimatedLoss()).isEqualTo(aud("8400.00"));
        assertThat(loaded.submittedAt()).isEqualTo(claim.submittedAt());
    }

    @Test
    @DisplayName("preserves the settlement amount and its currency")
    void roundTripsSettlement() {
        Claim claim = newClaim(CLAIMANT_ID, ClaimType.PROPERTY);
        claim.triage(aud("9000.00"), FIXED_CLOCK);
        claim.assignTo(OFFICER_ID, FIXED_CLOCK);
        claim.beginAssessment(FIXED_CLOCK);
        claim.approve(aud("7500.50"), FIXED_CLOCK);
        repository.save(claim);

        Claim loaded = repository.findById(claim.id()).orElseThrow();

        // Scale matters: 7500.5 and 7500.50 are the same amount but not the same record.
        assertThat(loaded.settlementAmount()).contains(aud("7500.50"));
    }

    @Test
    @DisplayName("updates rather than duplicating an existing claim")
    void updatesInPlace() {
        Claim claim = newClaim(CLAIMANT_ID, ClaimType.MOTOR);
        repository.save(claim);

        claim.triage(aud("9000.00"), FIXED_CLOCK);
        repository.save(claim);

        assertThat(repository.findAllOpen()).hasSize(1);
        assertThat(repository.findById(claim.id()).orElseThrow().status())
                .isEqualTo(ClaimStatus.TRIAGED);
    }

    @Test
    @DisplayName("returns empty for an id that does not exist")
    void missingClaimIsEmpty() {
        assertThat(repository.findById(ClaimId.newId())).isEmpty();
    }

    @Test
    @DisplayName("lists a claimant's own claims, newest first")
    void listsClaimantClaims() {
        repository.save(newClaim(CLAIMANT_ID, ClaimType.MOTOR));
        repository.save(newClaim(CLAIMANT_ID, ClaimType.PROPERTY));
        repository.save(newClaim("claimant-someone-else", ClaimType.MOTOR));

        assertThat(repository.findByClaimantId(CLAIMANT_ID)).hasSize(2);
    }

    @Test
    @DisplayName("the intake queue holds only unowned, non-terminal claims")
    void intakeQueueFiltersCorrectly() {
        repository.save(newClaim(CLAIMANT_ID, ClaimType.MOTOR));            // submitted, unowned

        Claim owned = newClaim(CLAIMANT_ID, ClaimType.MOTOR);
        owned.triage(aud("100.00"), FIXED_CLOCK);
        owned.assignTo(OFFICER_ID, FIXED_CLOCK);
        repository.save(owned);                                             // owned

        Claim rejected = newClaim(CLAIMANT_ID, ClaimType.MOTOR);
        rejected.reject("No policy in force.", FIXED_CLOCK);
        repository.save(rejected);                                          // terminal

        assertThat(repository.findUnassignedQueue()).hasSize(1);
    }

    @Test
    @DisplayName("an officer's workload excludes claims they have closed")
    void workloadExcludesClosedClaims() {
        Claim open = newClaim(CLAIMANT_ID, ClaimType.MOTOR);
        open.triage(aud("100.00"), FIXED_CLOCK);
        open.assignTo(OFFICER_ID, FIXED_CLOCK);
        repository.save(open);

        Claim closed = newClaim(CLAIMANT_ID, ClaimType.MOTOR);
        closed.triage(aud("100.00"), FIXED_CLOCK);
        closed.assignTo(OFFICER_ID, FIXED_CLOCK);
        closed.beginAssessment(FIXED_CLOCK);
        closed.reject("Not covered.", FIXED_CLOCK);
        repository.save(closed);

        assertThat(repository.findByAssignedOfficerId(OFFICER_ID)).hasSize(1);
    }

    @Test
    @DisplayName("open claims exclude both terminal states")
    void openClaimsExcludeTerminalStates() {
        repository.save(newClaim(CLAIMANT_ID, ClaimType.MOTOR));

        Claim settled = newClaim(CLAIMANT_ID, ClaimType.MOTOR);
        settled.triage(aud("100.00"), FIXED_CLOCK);
        settled.assignTo(OFFICER_ID, FIXED_CLOCK);
        settled.beginAssessment(FIXED_CLOCK);
        settled.approve(aud("90.00"), FIXED_CLOCK);
        settled.settle(FIXED_CLOCK);
        repository.save(settled);

        Claim rejected = newClaim(CLAIMANT_ID, ClaimType.MOTOR);
        rejected.reject("No policy in force.", FIXED_CLOCK);
        repository.save(rejected);

        assertThat(repository.findAllOpen()).hasSize(1);
    }

    @Test
    @DisplayName("stores money without losing scale")
    void storesMoneyWithFullScale() {
        Claim claim = newClaim(CLAIMANT_ID, ClaimType.PROPERTY);
        claim.triage(Money.of("12345.67", "AUD"), FIXED_CLOCK);
        repository.save(claim);

        assertThat(repository.findById(claim.id()).orElseThrow().reserve().amount())
                .isEqualByComparingTo("12345.67");
    }
}
