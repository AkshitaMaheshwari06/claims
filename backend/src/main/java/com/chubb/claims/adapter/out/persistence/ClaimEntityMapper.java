package com.chubb.claims.adapter.out.persistence;

import com.chubb.claims.domain.Claim;
import com.chubb.claims.domain.IncidentDetails;
import com.chubb.claims.domain.ClaimId;
import com.chubb.claims.domain.Money;

import java.util.Currency;

/**
 * Hand-written mapping between the aggregate and its row.
 *
 * <p>No MapStruct or reflection-based mapper: the aggregate exposes read-only accessors and is
 * rebuilt through an explicit {@code rehydrate} factory, which a generated mapper cannot use.
 * Hand-writing it is about thirty lines and keeps the translation obvious in review.
 */
final class ClaimEntityMapper {

    private ClaimEntityMapper() {
    }

    static Claim toDomain(ClaimEntity entity) {
        Currency currency = Currency.getInstance(entity.getCurrency());
        IncidentDetails incident = new IncidentDetails(
                entity.getIncidentDate(),
                entity.getDescription(),
                entity.getLocation(),
                new Money(entity.getEstimatedLoss(), currency));

        return Claim.rehydrate(
                new ClaimId(entity.getId()),
                entity.getPolicyNumber(),
                entity.getClaimantId(),
                entity.getType(),
                incident,
                entity.getSubmittedAt(),
                entity.getStatus(),
                new Money(entity.getReserve(), currency),
                entity.getSettlementAmount() == null ? null : new Money(entity.getSettlementAmount(), currency),
                entity.getAssignedOfficerId(),
                entity.getOutcomeReason(),
                entity.getOutstandingQuestion(),
                entity.getLastUpdatedAt());
    }

    /**
     * Copies aggregate state onto a (possibly already managed) entity. Mutating in place rather
     * than constructing a fresh entity is what allows Hibernate's {@code @Version} check to fire
     * on update instead of being reset on every save.
     */
    static void applyTo(Claim claim, ClaimEntity entity) {
        entity.setId(claim.id().value());
        entity.setPolicyNumber(claim.policyNumber());
        entity.setClaimantId(claim.claimantId());
        entity.setType(claim.type());
        entity.setIncidentDate(claim.incident().incidentDate());
        entity.setDescription(claim.incident().description());
        entity.setLocation(claim.incident().location());
        entity.setCurrency(claim.reserve().currency().getCurrencyCode());
        entity.setEstimatedLoss(claim.incident().estimatedLoss().amount());
        entity.setStatus(claim.status());
        entity.setReserve(claim.reserve().amount());
        entity.setSettlementAmount(claim.settlementAmount().map(Money::amount).orElse(null));
        entity.setAssignedOfficerId(claim.assignedOfficerId().orElse(null));
        entity.setOutcomeReason(claim.outcomeReason().orElse(null));
        entity.setOutstandingQuestion(claim.outstandingQuestion().orElse(null));
        entity.setSubmittedAt(claim.submittedAt());
        entity.setLastUpdatedAt(claim.lastUpdatedAt());
    }
}
