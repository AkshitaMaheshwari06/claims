package com.chubb.claims.adapter.in.web;

import com.chubb.claims.adapter.in.web.dto.ClaimDtos;
import com.chubb.claims.application.ClaimApplicationService;
import com.chubb.claims.application.command.ClaimCommands;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Everything a claims officer can do.
 *
 * <p>The lifecycle actions are modelled as sub-resources ({@code /triage}, {@code /approval})
 * rather than a single {@code PATCH {status: "APPROVED"}}. Each action carries different data
 * and different authority, and naming them makes the audit log and the API docs read like the
 * business process instead of like a table.
 */
@RestController
@RequestMapping("/api/staff/claims")
@Tag(name = "Claims officer", description = "Triage, assessment and decisioning")
public class ClaimsOfficerController {

    private final ClaimApplicationService claims;

    public ClaimsOfficerController(ClaimApplicationService claims) {
        this.claims = claims;
    }

    /** Unowned work available to the whole team. */
    @GetMapping("/queue")
    public List<ClaimDtos.ClaimSummaryView> intakeQueue() {
        return claims.listIntakeQueue().stream().map(ClaimDtos.ClaimSummaryView::from).toList();
    }

    /** The signed-in officer's own workload. */
    @GetMapping("/mine")
    public List<ClaimDtos.ClaimSummaryView> myWorkload(@RequestHeader("X-User-Id") String officerId) {
        return claims.listWorkloadFor(officerId).stream().map(ClaimDtos.ClaimSummaryView::from).toList();
    }

    @GetMapping("/{claimId}")
    public ClaimDtos.ClaimDetailView detail(@PathVariable String claimId) {
        return ClaimDtos.ClaimDetailView.from(claims.getById(claimId));
    }

    @PostMapping("/{claimId}/triage")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void triage(@PathVariable String claimId, @Valid @RequestBody ClaimDtos.MoneyRequest request) {
        claims.triage(new ClaimCommands.TriageClaim(claimId, request.toMoney()));
    }

    /**
     * Take ownership. The body is optional: with no body the caller assigns the claim to
     * themselves, which is the common case (officers pull work rather than having it pushed).
     */
    @PostMapping("/{claimId}/assignment")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void assign(@PathVariable String claimId,
                       @RequestHeader("X-User-Id") String callerId,
                       @RequestBody(required = false) ClaimDtos.AssignRequest request) {
        String officerId = request == null ? callerId : request.officerId();
        claims.assign(new ClaimCommands.AssignClaim(claimId, officerId));
    }

    @PostMapping("/{claimId}/assessment")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void beginAssessment(@PathVariable String claimId) {
        claims.beginAssessment(claimId);
    }

    @PostMapping("/{claimId}/information-request")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void requestInformation(@PathVariable String claimId,
                                   @Valid @RequestBody ClaimDtos.TextRequest request) {
        claims.requestInformation(new ClaimCommands.RequestInformation(claimId, request.text()));
    }

    @PostMapping("/{claimId}/reserve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void adjustReserve(@PathVariable String claimId,
                              @Valid @RequestBody ClaimDtos.MoneyRequest request) {
        claims.adjustReserve(new ClaimCommands.AdjustReserve(claimId, request.toMoney()));
    }

    @PostMapping("/{claimId}/approval")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void approve(@PathVariable String claimId, @Valid @RequestBody ClaimDtos.MoneyRequest request) {
        claims.approve(new ClaimCommands.ApproveClaim(claimId, request.toMoney()));
    }

    @PostMapping("/{claimId}/rejection")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reject(@PathVariable String claimId, @Valid @RequestBody ClaimDtos.TextRequest request) {
        claims.reject(new ClaimCommands.RejectClaim(claimId, request.text()));
    }

    @PostMapping("/{claimId}/settlement")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void settle(@PathVariable String claimId) {
        claims.settle(claimId);
    }
}
