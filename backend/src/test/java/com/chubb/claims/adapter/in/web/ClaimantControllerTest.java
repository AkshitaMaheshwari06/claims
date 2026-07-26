package com.chubb.claims.adapter.in.web;

import com.chubb.claims.application.ClaimAccessDeniedException;
import com.chubb.claims.application.ClaimApplicationService;
import com.chubb.claims.application.ClaimNotFoundException;
import com.chubb.claims.application.command.ClaimCommands;
import com.chubb.claims.domain.ClaimId;
import com.chubb.claims.domain.InvalidClaimTransitionException;
import com.chubb.claims.domain.ClaimStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static com.chubb.claims.support.ClaimFixtures.CLAIMANT_ID;
import static com.chubb.claims.support.ClaimFixtures.aSubmittedClaim;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web-layer slice. The application service is mocked here on purpose: these tests are about
 * HTTP - status codes, headers, validation, error mapping - and duplicating the lifecycle
 * assertions at this level would make them slower without making them stronger.
 */
@WebMvcTest(ClaimantController.class)
@DisplayName("ClaimantController")
class ClaimantControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ClaimApplicationService claims;

    private static final Map<String, Object> VALID_REQUEST = Map.of(
            "policyNumber", "MOT-100234",
            "type", "MOTOR",
            "incidentDate", "2026-03-10",
            "description", "Rear-ended at a roundabout.",
            "location", "Parramatta NSW",
            "estimatedLoss", "8400.00",
            "currency", "AUD");

    private String json(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    @Test
    @DisplayName("returns 201 with a Location header when a claim is lodged")
    void createsClaim() throws Exception {
        ClaimId id = ClaimId.newId();
        given(claims.submitClaim(any())).willReturn(id);
        given(claims.getById(id.toString())).willReturn(aSubmittedClaim());

        mockMvc.perform(post("/api/claimant/claims")
                        .header("X-User-Id", CLAIMANT_ID)
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(VALID_REQUEST)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location",
                        org.hamcrest.Matchers.endsWith("/api/claimant/claims/" + id)))
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.status").value(ClaimStatus.SUBMITTED.name()));
    }

    @Test
    @DisplayName("passes the idempotency key through to the service")
    void forwardsIdempotencyKey() throws Exception {
        ClaimId id = ClaimId.newId();
        given(claims.submitClaim(any())).willReturn(id);
        given(claims.getById(anyString())).willReturn(aSubmittedClaim());

        mockMvc.perform(post("/api/claimant/claims")
                .header("X-User-Id", CLAIMANT_ID)
                .header("Idempotency-Key", "retry-me")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(VALID_REQUEST)));

        ArgumentCaptor<ClaimCommands.SubmitClaim> captor =
                ArgumentCaptor.forClass(ClaimCommands.SubmitClaim.class);
        verify(claims).submitClaim(captor.capture());
        assertThat(captor.getValue().idempotencyKey()).isEqualTo("retry-me");
        assertThat(captor.getValue().claimantId()).isEqualTo(CLAIMANT_ID);
    }

    @Test
    @DisplayName("rejects a submission with no idempotency key")
    void requiresIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/claimant/claims")
                        .header("X-User-Id", CLAIMANT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(VALID_REQUEST)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("returns 400 with field detail when the body fails validation")
    void validatesBody() throws Exception {
        Map<String, Object> missingPolicy = new java.util.HashMap<>(VALID_REQUEST);
        missingPolicy.put("policyNumber", "");

        mockMvc.perform(post("/api/claimant/claims")
                        .header("X-User-Id", CLAIMANT_ID)
                        .header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(missingPolicy)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("policyNumber")));
    }

    @Test
    @DisplayName("lists the caller's own claims")
    void listsOwnClaims() throws Exception {
        given(claims.listForClaimant(CLAIMANT_ID)).willReturn(List.of(aSubmittedClaim()));

        mockMvc.perform(get("/api/claimant/claims").header("X-User-Id", CLAIMANT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].policyNumber").value("MOT-100234"));
    }

    @Test
    @DisplayName("returns the allowed next steps alongside the claim detail")
    void exposesAllowedTransitions() throws Exception {
        given(claims.getForClaimant(anyString(), anyString())).willReturn(aSubmittedClaim());

        // The client renders actions from this rather than re-implementing the state machine.
        mockMvc.perform(get("/api/claimant/claims/{id}", ClaimId.newId())
                        .header("X-User-Id", CLAIMANT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowedTransitions").isArray());
    }

    @Test
    @DisplayName("returns 404 for an unknown claim")
    void unknownClaimIsNotFound() throws Exception {
        ClaimId id = ClaimId.newId();
        given(claims.getForClaimant(anyString(), anyString()))
                .willThrow(new ClaimNotFoundException(id));

        mockMvc.perform(get("/api/claimant/claims/{id}", id).header("X-User-Id", CLAIMANT_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CLAIM_NOT_FOUND"));
    }

    @Test
    @DisplayName("returns 404, not 403, for someone else's claim")
    void otherPeoplesClaimsLookLikeTheyDoNotExist() throws Exception {
        ClaimId id = ClaimId.newId();
        given(claims.getForClaimant(anyString(), anyString()))
                .willThrow(new ClaimAccessDeniedException(id, "claimant-intruder"));

        // A 403 would confirm the claim exists, which is itself a disclosure.
        mockMvc.perform(get("/api/claimant/claims/{id}", id).header("X-User-Id", "claimant-intruder"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("claim not found"));
    }

    @Test
    @DisplayName("returns 204 when the claimant answers a question")
    void suppliesInformation() throws Exception {
        mockMvc.perform(post("/api/claimant/claims/{id}/information", ClaimId.newId())
                        .header("X-User-Id", CLAIMANT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("text", "Quote attached."))))
                .andExpect(status().isNoContent());

        verify(claims).supplyInformation(any());
    }

    @Test
    @DisplayName("returns 409 when the claim is not in a state that accepts the action")
    void invalidTransitionIsAConflict() throws Exception {
        willThrow(new InvalidClaimTransitionException(ClaimStatus.SETTLED, ClaimStatus.UNDER_ASSESSMENT))
                .given(claims).supplyInformation(any());

        // 409 rather than 400: the payload was fine, the claim had simply moved on.
        mockMvc.perform(post("/api/claimant/claims/{id}/information", ClaimId.newId())
                        .header("X-User-Id", CLAIMANT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("text", "Quote attached."))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_CLAIM_TRANSITION"));
    }
}
