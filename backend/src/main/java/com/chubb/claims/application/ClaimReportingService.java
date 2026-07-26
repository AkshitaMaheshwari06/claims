package com.chubb.claims.application;

import com.chubb.claims.application.port.ClaimRepository;
import com.chubb.claims.domain.Claim;
import com.chubb.claims.domain.ClaimStatus;
import com.chubb.claims.domain.ClaimType;
import com.chubb.claims.domain.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.Comparator;
import java.util.Currency;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Manager-facing reporting: outstanding liability exposure and team workload.
 *
 * <p>Computed from the write model for now. The aggregation is deliberately isolated behind
 * this one class so that swapping it for a Kafka-fed read model is a change to this file plus
 * a projection consumer, not a change to every dashboard endpoint. See ADR-004.
 */
@Service
public class ClaimReportingService {

    private final ClaimRepository claims;
    private final Clock clock;

    public ClaimReportingService(ClaimRepository claims, Clock clock) {
        this.claims = claims;
        this.clock = clock;
    }

    /** Total money we currently expect to pay, broken down so a manager can see where it sits. */
    @Transactional(readOnly = true)
    public ExposureSnapshot exposure(Currency currency) {
        List<Claim> open = claims.findAllOpen();
        Money total = Money.zero(currency);
        Map<ClaimStatus, Money> byStatus = new EnumMap<>(ClaimStatus.class);
        Map<ClaimType, Money> byType = new EnumMap<>(ClaimType.class);
        int countedClaims = 0;

        for (Claim claim : open) {
            Money exposure = claim.outstandingExposure();
            if (!exposure.currency().equals(currency)) {
                continue; // out-of-currency claims are reported in their own market's snapshot
            }
            countedClaims++;
            total = total.plus(exposure);
            byStatus.merge(claim.status(), exposure, Money::plus);
            byType.merge(claim.type(), exposure, Money::plus);
        }
        // Counts the claims in this snapshot's currency only, so the count and the total
        // always describe the same set of claims.
        return new ExposureSnapshot(currency, total, countedClaims, byStatus, byType);
    }

    /** One row per officer, plus the unowned intake queue, so a manager can rebalance work. */
    @Transactional(readOnly = true)
    public TeamWorkload teamWorkload() {
        List<Claim> open = claims.findAllOpen();
        Map<String, Integer> perOfficer = new java.util.TreeMap<>();
        int unassigned = 0;
        int awaitingClaimant = 0;

        for (Claim claim : open) {
            if (claim.status() == ClaimStatus.INFO_REQUESTED) {
                awaitingClaimant++;
            }
            if (claim.assignedOfficerId().isEmpty()) {
                unassigned++;
            } else {
                perOfficer.merge(claim.assignedOfficerId().get(), 1, Integer::sum);
            }
        }
        return new TeamWorkload(perOfficer, unassigned, awaitingClaimant, oldestUntouchedHours(open));
    }

    /**
     * Age in hours of the oldest claim still waiting on us. This is the number that tells a
     * manager whether the team is keeping up, which a raw open-claim count does not.
     */
    private long oldestUntouchedHours(List<Claim> open) {
        return open.stream()
                .filter(Claim::isAwaitingInsurerAction)
                .map(Claim::lastUpdatedAt)
                .min(Comparator.naturalOrder())
                .map(oldest -> Duration.between(oldest, clock.instant()).toHours())
                .orElse(0L);
    }

    public record ExposureSnapshot(Currency currency, Money totalOutstanding, int openClaimCount,
                                   Map<ClaimStatus, Money> byStatus, Map<ClaimType, Money> byType) {}

    public record TeamWorkload(Map<String, Integer> openClaimsPerOfficer, int unassignedCount,
                               int awaitingClaimantCount, long oldestUntouchedHours) {}
}
