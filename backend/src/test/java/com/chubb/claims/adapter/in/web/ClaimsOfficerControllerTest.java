package com.chubb.claims.adapter.in.web;

import com.chubb.claims.application.ClaimApplicationService;
import com.chubb.claims.application.command.ClaimCommands;
import com.chubb.claims.domain.ClaimId;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static com.chubb.claims.support.ClaimFixtures.OFFICER_ID;
import static com.chubb.claims.support.ClaimFixtures.aSubmittedClaim;
import static com.chubb.claims.support.ClaimFixtures.aTriagedClaim;
import static com.chubb.claims.support.ClaimFixtures.aud;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ClaimsOfficerController.class)
@DisplayName("ClaimsOfficerController")
class ClaimsOfficerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ClaimApplicationService claims;

    private String json(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    @Test
    @DisplayName("serves the shared intake queue")
    void servesIntakeQueue() throws Exception {
        given(claims.listIntakeQueue()).willReturn(List.of(aSubmittedClaim()));

        mockMvc.perform(get("/api/staff/claims/queue"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("SUBMITTED"));
    }

    @Test
    @DisplayName("serves the signed-in officer's own workload")
    void servesOwnWorkload() throws Exception {
        given(claims.listWorkloadFor(OFFICER_ID)).willReturn(List.of(aTriagedClaim()));

        mockMvc.perform(get("/api/staff/claims/mine").header("X-User-Id", OFFICER_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @DisplayName("triage takes an opening reserve and returns 204")
    void triages() throws Exception {
        mockMvc.perform(post("/api/staff/claims/{id}/triage", ClaimId.newId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", "9000.00", "currency", "AUD"))))
                .andExpect(status().isNoContent());

        ArgumentCaptor<ClaimCommands.TriageClaim> captor =
                ArgumentCaptor.forClass(ClaimCommands.TriageClaim.class);
        verify(claims).triage(captor.capture());
        assertThat(captor.getValue().openingReserve()).isEqualTo(aud("9000.00"));
    }

    @Test
    @DisplayName("an officer with no body assigns the claim to themselves")
    void selfAssignsWithoutABody() throws Exception {
        mockMvc.perform(post("/api/staff/claims/{id}/assignment", ClaimId.newId())
                        .header("X-User-Id", OFFICER_ID))
                .andExpect(status().isNoContent());

        ArgumentCaptor<ClaimCommands.AssignClaim> captor =
                ArgumentCaptor.forClass(ClaimCommands.AssignClaim.class);
        verify(claims).assign(captor.capture());
        // Officers pull work off the queue; making them name themselves would be pure ceremony.
        assertThat(captor.getValue().officerId()).isEqualTo(OFFICER_ID);
    }

    @Test
    @DisplayName("a supervisor can assign the claim to a named officer")
    void assignsToNamedOfficer() throws Exception {
        mockMvc.perform(post("/api/staff/claims/{id}/assignment", ClaimId.newId())
                        .header("X-User-Id", "officer-supervisor")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("officerId", "officer-priya"))))
                .andExpect(status().isNoContent());

        ArgumentCaptor<ClaimCommands.AssignClaim> captor =
                ArgumentCaptor.forClass(ClaimCommands.AssignClaim.class);
        verify(claims).assign(captor.capture());
        assertThat(captor.getValue().officerId()).isEqualTo("officer-priya");
    }

    @Test
    @DisplayName("rejects a negative reserve before it reaches the domain")
    void rejectsNegativeReserve() throws Exception {
        mockMvc.perform(post("/api/staff/claims/{id}/reserve", ClaimId.newId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", "-1.00", "currency", "AUD"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    @DisplayName("rejects a decision with no rejection reason")
    void rejectsBlankRejectionReason() throws Exception {
        mockMvc.perform(post("/api/staff/claims/{id}/rejection", ClaimId.newId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("text", "   "))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("approval, information requests and settlement all return 204")
    void remainingActionsReturnNoContent() throws Exception {
        String id = ClaimId.newId().toString();

        mockMvc.perform(post("/api/staff/claims/{id}/assessment", id))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/staff/claims/{id}/information-request", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("text", "Send the repairer's quote."))))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/staff/claims/{id}/approval", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", "7500.00", "currency", "AUD"))))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/staff/claims/{id}/settlement", id))
                .andExpect(status().isNoContent());

        verify(claims).beginAssessment(id);
        verify(claims).requestInformation(any());
        verify(claims).approve(any());
        verify(claims).settle(id);
    }

    @Test
    @DisplayName("serves a full claim detail to staff without an ownership check")
    void servesDetailToStaff() throws Exception {
        given(claims.getById(anyString())).willReturn(aTriagedClaim());

        mockMvc.perform(get("/api/staff/claims/{id}", ClaimId.newId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.status").value("TRIAGED"))
                .andExpect(jsonPath("$.description").value("Rear-ended at a roundabout."));
    }
}
