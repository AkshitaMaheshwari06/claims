package com.chubb.claims.adapter.in.web.dto;

import com.chubb.claims.domain.Claim;
import com.chubb.claims.domain.ClaimStatus;
import com.chubb.claims.domain.ClaimType;
import com.chubb.claims.domain.IncidentDetails;
import com.chubb.claims.domain.Money;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Set;

/**
 * Wire contract. Kept separate from the domain on purpose: the aggregate should be free to
 * change shape without breaking the Angular client, and the client should not be able to set
 * fields (status, reserve) that only the domain is allowed to decide.
 */
public final class ClaimDtos {

    private ClaimDtos() {
    }

    // ------------------------------------------------------------------ requests

    public record SubmitClaimRequest(
            @NotBlank @Size(max = 40) String policyNumber,
            @NotNull ClaimType type,
            @NotNull LocalDate incidentDate,
            @NotBlank @Size(max = IncidentDetails.MAX_DESCRIPTION_LENGTH) String description,
            @NotBlank @Size(max = 200) String location,
            @NotNull @DecimalMin("0.00") BigDecimal estimatedLoss,
            @NotBlank @Size(min = 3, max = 3) String currency) {

        public IncidentDetails toIncidentDetails() {
            return new IncidentDetails(incidentDate, description, location,
                    new Money(estimatedLoss, Currency.getInstance(currency)));
        }
    }

    public record MoneyRequest(
            @NotNull @DecimalMin("0.00") BigDecimal amount,
            @NotBlank @Size(min = 3, max = 3) String currency) {

        public Money toMoney() {
            return new Money(amount, Currency.getInstance(currency));
        }
    }

    public record TextRequest(@NotBlank @Size(max = 2000) String text) {}

    public record AssignRequest(@NotBlank String officerId) {}

    // ----------------------------------------------------------------- responses

    public record MoneyView(BigDecimal amount, String currency) {
        public static MoneyView from(Money money) {
            return new MoneyView(money.amount(), money.currency().getCurrencyCode());
        }
    }

    /** Compact shape for lists and queues — enough to triage without a second round trip. */
    public record ClaimSummaryView(String id, String policyNumber, ClaimType type, ClaimStatus status,
                                   LocalDate incidentDate, MoneyView estimatedLoss, MoneyView reserve,
                                   String assignedOfficerId, Instant submittedAt, Instant lastUpdatedAt) {

        public static ClaimSummaryView from(Claim claim) {
            return new ClaimSummaryView(
                    claim.id().toString(),
                    claim.policyNumber(),
                    claim.type(),
                    claim.status(),
                    claim.incident().incidentDate(),
                    MoneyView.from(claim.incident().estimatedLoss()),
                    MoneyView.from(claim.reserve()),
                    claim.assignedOfficerId().orElse(null),
                    claim.submittedAt(),
                    claim.lastUpdatedAt());
        }
    }

    /**
     * Full shape for the detail screen. {@code allowedTransitions} is returned by the server so
     * the Angular client renders exactly the actions the domain will accept, instead of
     * re-implementing the state machine in TypeScript and drifting from it.
     */
    public record ClaimDetailView(ClaimSummaryView summary, String description, String location,
                                  MoneyView settlementAmount, String outcomeReason,
                                  String outstandingQuestion, Set<ClaimStatus> allowedTransitions) {

        public static ClaimDetailView from(Claim claim) {
            return new ClaimDetailView(
                    ClaimSummaryView.from(claim),
                    claim.incident().description(),
                    claim.incident().location(),
                    claim.settlementAmount().map(MoneyView::from).orElse(null),
                    claim.outcomeReason().orElse(null),
                    claim.outstandingQuestion().orElse(null),
                    claim.status().allowedTransitions());
        }
    }

    public record ClaimCreatedView(String id, ClaimStatus status) {}

    /** RFC 7807-ish error body. One shape for every failure keeps the client's handling simple. */
    public record ApiError(String code, String message, Instant timestamp) {
        public static ApiError of(String code, String message) {
            return new ApiError(code, message, Instant.now());
        }
    }
}
