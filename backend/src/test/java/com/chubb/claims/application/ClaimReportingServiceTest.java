package com.chubb.claims.application;

import com.chubb.claims.domain.Claim;
import com.chubb.claims.domain.ClaimId;
import com.chubb.claims.domain.ClaimStatus;
import com.chubb.claims.domain.ClaimType;
import com.chubb.claims.domain.IncidentDetails;
import com.chubb.claims.domain.Money;
import com.chubb.claims.support.ClaimFixtures;
import com.chubb.claims.support.InMemoryClaimRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Currency;

import static com.chubb.claims.support.ClaimFixtures.FIXED_CLOCK;
import static com.chubb.claims.support.ClaimFixtures.OFFICER_ID;
import static com.chubb.claims.support.ClaimFixtures.aud;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exposure and workload are the numbers a manager makes decisions on, so the tests here are
 * mostly about what must be excluded: settled claims, rejected claims, and other markets.
 */
@DisplayName("ClaimReportingService")
class ClaimReportingServiceTest {

    private static final Currency AUD = Currency.getInstance("AUD");

    private InMemoryClaimRepository claims;
    private ClaimReportingService reporting;

    @BeforeEach
    void setUp() {
        claims = new InMemoryClaimRepository();
        reporting = new ClaimReportingService(claims, FIXED_CLOCK);
    }

    private Claim openClaim(String reserve, String officerId, ClaimType type, String currencyCode) {
        Claim claim = Claim.submit(ClaimId.newId(), "POL-1", "claimant-a", type,
                new IncidentDetails(LocalDate.of(2026, 3, 1), "Incident.", "Sydney NSW",
                        Money.of(reserve, currencyCode)),
                FIXED_CLOCK);
        claim.triage(Money.of(reserve, currencyCode), FIXED_CLOCK);
        if (officerId != null) {
            claim.assignTo(officerId, FIXED_CLOCK);
        }
        claims.save(claim);
        return claim;
    }

    @Test
    @DisplayName("totals the reserves of open claims")
    void totalsOpenReserves() {
        openClaim("10000.00", OFFICER_ID, ClaimType.MOTOR, "AUD");
        openClaim("5000.00", null, ClaimType.PROPERTY, "AUD");

        var snapshot = reporting.exposure(AUD);

        assertThat(snapshot.totalOutstanding()).isEqualTo(aud("15000.00"));
        assertThat(snapshot.openClaimCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("excludes settled claims from exposure")
    void excludesSettledClaims() {
        Claim settled = openClaim("10000.00", OFFICER_ID, ClaimType.MOTOR, "AUD");
        settled.beginAssessment(FIXED_CLOCK);
        settled.approve(aud("9000.00"), FIXED_CLOCK);
        settled.settle(FIXED_CLOCK);
        claims.save(settled);

        // Paid out. It is no longer money we expect to pay.
        assertThat(reporting.exposure(AUD).totalOutstanding()).isEqualTo(aud("0.00"));
    }

    @Test
    @DisplayName("excludes rejected claims from exposure")
    void excludesRejectedClaims() {
        Claim rejected = openClaim("10000.00", OFFICER_ID, ClaimType.MOTOR, "AUD");
        rejected.reject("Not covered under this policy.", FIXED_CLOCK);
        claims.save(rejected);

        assertThat(reporting.exposure(AUD).totalOutstanding()).isEqualTo(aud("0.00"));
    }

    @Test
    @DisplayName("reports one market at a time")
    void separatesCurrencies() {
        openClaim("10000.00", OFFICER_ID, ClaimType.MOTOR, "AUD");
        openClaim("4000.00", OFFICER_ID, ClaimType.MOTOR, "SGD");

        // Adding SGD to AUD would produce a number that is true of nothing.
        assertThat(reporting.exposure(AUD).totalOutstanding()).isEqualTo(aud("10000.00"));
        assertThat(reporting.exposure(Currency.getInstance("SGD")).totalOutstanding())
                .isEqualTo(Money.of("4000.00", "SGD"));
    }

    @Test
    @DisplayName("breaks exposure down by status and by line of business")
    void breaksDownExposure() {
        openClaim("10000.00", OFFICER_ID, ClaimType.MOTOR, "AUD");
        openClaim("5000.00", null, ClaimType.PROPERTY, "AUD");

        var snapshot = reporting.exposure(AUD);

        assertThat(snapshot.byStatus()).containsEntry(ClaimStatus.ASSIGNED, aud("10000.00"));
        assertThat(snapshot.byStatus()).containsEntry(ClaimStatus.TRIAGED, aud("5000.00"));
        assertThat(snapshot.byType()).containsEntry(ClaimType.MOTOR, aud("10000.00"));
        assertThat(snapshot.byType()).containsEntry(ClaimType.PROPERTY, aud("5000.00"));
    }

    @Test
    @DisplayName("reports zero exposure when nothing is open")
    void handlesEmptyPortfolio() {
        var snapshot = reporting.exposure(AUD);

        assertThat(snapshot.totalOutstanding()).isEqualTo(aud("0.00"));
        assertThat(snapshot.openClaimCount()).isZero();
    }

    @Test
    @DisplayName("counts open claims per officer and the unowned queue")
    void countsWorkload() {
        openClaim("10000.00", OFFICER_ID, ClaimType.MOTOR, "AUD");
        openClaim("2000.00", OFFICER_ID, ClaimType.MOTOR, "AUD");
        openClaim("5000.00", null, ClaimType.PROPERTY, "AUD");

        var workload = reporting.teamWorkload();

        assertThat(workload.openClaimsPerOfficer()).containsEntry(OFFICER_ID, 2);
        assertThat(workload.unassignedCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("separates work waiting on the claimant from work waiting on us")
    void separatesBlockedWork() {
        Claim parked = openClaim("10000.00", OFFICER_ID, ClaimType.MOTOR, "AUD");
        parked.beginAssessment(FIXED_CLOCK);
        parked.requestInformation("Send the police report.", FIXED_CLOCK);
        claims.save(parked);

        var workload = reporting.teamWorkload();

        // Counting these as team backlog would make an officer look behind when they are not.
        assertThat(workload.awaitingClaimantCount()).isEqualTo(1);
        assertThat(workload.oldestUntouchedHours()).isZero();
    }

    @Test
    @DisplayName("ages the oldest claim still waiting on us")
    void agesOldestUntouchedClaim() {
        openClaim("10000.00", OFFICER_ID, ClaimType.MOTOR, "AUD");
        Clock twoDaysLater = Clock.fixed(ClaimFixtures.NOW.plusSeconds(48 * 3600), ZoneOffset.UTC);

        var workload = new ClaimReportingService(claims, twoDaysLater).teamWorkload();

        // The number that tells a manager the team is falling behind; a raw open count does not.
        assertThat(workload.oldestUntouchedHours()).isEqualTo(48);
    }

    @Test
    @DisplayName("reports a zero age when there is no outstanding work")
    void handlesEmptyWorkload() {
        var workload = reporting.teamWorkload();

        assertThat(workload.oldestUntouchedHours()).isZero();
        assertThat(workload.openClaimsPerOfficer()).isEmpty();
        assertThat(workload.unassignedCount()).isZero();
    }
}
