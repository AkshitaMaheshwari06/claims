package com.chubb.claims.adapter.in.web;

import com.chubb.claims.adapter.in.web.dto.ClaimDtos;
import com.chubb.claims.application.ClaimApplicationService;
import com.chubb.claims.application.command.ClaimCommands;
import com.chubb.claims.domain.ClaimId;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * Everything a claimant can do: lodge an incident, track it, answer questions.
 *
 * <p>{@code X-User-Id} stands in for the subject claim of the JWT that Chubb's API gateway
 * would inject. Real authentication was consciously left out of a three-hour build — see
 * ADR-006 — but every claimant read and write is still ownership-checked in the application
 * layer, so wiring in a real token is a change to one filter, not to every endpoint.
 */
@RestController
@RequestMapping("/api/claimant/claims")
@Tag(name = "Claimant", description = "Claim lodgement and tracking for policyholders")
public class ClaimantController {

    private final ClaimApplicationService claims;

    public ClaimantController(ClaimApplicationService claims) {
        this.claims = claims;
    }

    /**
     * Lodge a claim. {@code Idempotency-Key} is required: mobile clients retry, and two
     * identical claims for one incident is a data-quality problem that reaches the manager
     * dashboard as double-counted exposure.
     */
    @PostMapping
    public ResponseEntity<ClaimDtos.ClaimCreatedView> submit(
            @RequestHeader("X-User-Id") String claimantId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody ClaimDtos.SubmitClaimRequest request,
            UriComponentsBuilder uriBuilder) {

        ClaimId id = claims.submitClaim(new ClaimCommands.SubmitClaim(
                request.policyNumber(), claimantId, request.type(),
                request.toIncidentDetails(), idempotencyKey));

        URI location = uriBuilder.path("/api/claimant/claims/{id}").build(id.toString());
        return ResponseEntity.created(location)
                .body(new ClaimDtos.ClaimCreatedView(id.toString(),
                        claims.getById(id.toString()).status()));
    }

    @GetMapping
    public List<ClaimDtos.ClaimSummaryView> myClaims(@RequestHeader("X-User-Id") String claimantId) {
        return claims.listForClaimant(claimantId).stream()
                .map(ClaimDtos.ClaimSummaryView::from)
                .toList();
    }

    @GetMapping("/{claimId}")
    public ClaimDtos.ClaimDetailView track(@RequestHeader("X-User-Id") String claimantId,
                                           @PathVariable String claimId) {
        return ClaimDtos.ClaimDetailView.from(claims.getForClaimant(claimId, claimantId));
    }

    /** Answer the outstanding question and hand the claim back to the assessing officer. */
    @PostMapping("/{claimId}/information")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supplyInformation(@RequestHeader("X-User-Id") String claimantId,
                                  @PathVariable String claimId,
                                  @Valid @RequestBody ClaimDtos.TextRequest request) {
        claims.supplyInformation(new ClaimCommands.SupplyInformation(claimId, claimantId, request.text()));
    }
}
