package com.chubb.claims.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import com.chubb.claims.domain.ClaimStatus;
import com.chubb.claims.domain.ClaimType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Persistence shape of a claim. Kept separate from the {@code Claim} aggregate so that JPA's
 * requirements (no-arg constructor, mutable fields, public setters) do not force the domain
 * model to give up its invariants.
 *
 * <p>Indexes reflect the three access patterns the UI actually has: a claimant listing their
 * own claims, an officer listing their workload, and the team pulling from the unassigned
 * queue. Enums are stored as {@code STRING}: ordinal storage silently corrupts every row the
 * day someone inserts a new value in the middle of the enum.
 */
@Entity
@Table(name = "claim", indexes = {
        @Index(name = "idx_claim_claimant", columnList = "claimant_id, submitted_at"),
        @Index(name = "idx_claim_officer", columnList = "assigned_officer_id, status"),
        @Index(name = "idx_claim_status", columnList = "status, submitted_at")
})
public class ClaimEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "policy_number", nullable = false, length = 40)
    private String policyNumber;

    @Column(name = "claimant_id", nullable = false, length = 64)
    private String claimantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "claim_type", nullable = false, length = 20)
    private ClaimType type;

    @Column(name = "incident_date", nullable = false)
    private LocalDate incidentDate;

    @Column(name = "description", nullable = false, length = 2000)
    private String description;

    @Column(name = "location", nullable = false, length = 200)
    private String location;

    /** One currency per claim: the reserve, the estimate and the settlement always agree. */
    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "estimated_loss", nullable = false, precision = 19, scale = 2)
    private BigDecimal estimatedLoss;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ClaimStatus status;

    @Column(name = "reserve", nullable = false, precision = 19, scale = 2)
    private BigDecimal reserve;

    @Column(name = "settlement_amount", precision = 19, scale = 2)
    private BigDecimal settlementAmount;

    @Column(name = "assigned_officer_id", length = 64)
    private String assignedOfficerId;

    @Column(name = "outcome_reason", length = 2000)
    private String outcomeReason;

    @Column(name = "outstanding_question", length = 2000)
    private String outstandingQuestion;

    @Column(name = "submitted_at", nullable = false)
    private Instant submittedAt;

    @Column(name = "last_updated_at", nullable = false)
    private Instant lastUpdatedAt;

    /**
     * Optimistic lock. Two officers can open the same claim from the shared queue; without
     * this the second write silently overwrites the first officer's decision.
     */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected ClaimEntity() {
        // required by JPA
    }

    // ------------------------------------------------------------ accessors

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getPolicyNumber() { return policyNumber; }
    public void setPolicyNumber(String policyNumber) { this.policyNumber = policyNumber; }
    public String getClaimantId() { return claimantId; }
    public void setClaimantId(String claimantId) { this.claimantId = claimantId; }
    public ClaimType getType() { return type; }
    public void setType(ClaimType type) { this.type = type; }
    public LocalDate getIncidentDate() { return incidentDate; }
    public void setIncidentDate(LocalDate incidentDate) { this.incidentDate = incidentDate; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public BigDecimal getEstimatedLoss() { return estimatedLoss; }
    public void setEstimatedLoss(BigDecimal estimatedLoss) { this.estimatedLoss = estimatedLoss; }
    public ClaimStatus getStatus() { return status; }
    public void setStatus(ClaimStatus status) { this.status = status; }
    public BigDecimal getReserve() { return reserve; }
    public void setReserve(BigDecimal reserve) { this.reserve = reserve; }
    public BigDecimal getSettlementAmount() { return settlementAmount; }
    public void setSettlementAmount(BigDecimal settlementAmount) { this.settlementAmount = settlementAmount; }
    public String getAssignedOfficerId() { return assignedOfficerId; }
    public void setAssignedOfficerId(String assignedOfficerId) { this.assignedOfficerId = assignedOfficerId; }
    public String getOutcomeReason() { return outcomeReason; }
    public void setOutcomeReason(String outcomeReason) { this.outcomeReason = outcomeReason; }
    public String getOutstandingQuestion() { return outstandingQuestion; }
    public void setOutstandingQuestion(String outstandingQuestion) { this.outstandingQuestion = outstandingQuestion; }
    public Instant getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(Instant submittedAt) { this.submittedAt = submittedAt; }
    public Instant getLastUpdatedAt() { return lastUpdatedAt; }
    public void setLastUpdatedAt(Instant lastUpdatedAt) { this.lastUpdatedAt = lastUpdatedAt; }
    public long getVersion() { return version; }
}
