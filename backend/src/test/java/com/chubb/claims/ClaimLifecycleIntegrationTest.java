package com.chubb.claims;

import com.chubb.claims.adapter.out.messaging.OutboxEventEntity;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * One end-to-end journey through the real wiring: HTTP in, aggregate, JPA, outbox, HTTP out.
 *
 * <p>Deliberately a single test rather than a suite. The slices above already cover the branches;
 * what this proves is that the pieces are connected - that the controller reaches the service,
 * that the service's events land in the outbox in the same transaction, and that the manager
 * dashboard reflects a decision made through the API a moment earlier. That is the failure the
 * unit tests structurally cannot catch.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "claims.seed-data=false",   // the test builds its own data; seeded rows would skew totals
        "claims.kafka.enabled=false"
})
@DisplayName("Claim lifecycle, end to end")
class ClaimLifecycleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EntityManager entityManager;

    private static final String CLAIMANT = "claimant-anita";
    private static final String OFFICER = "officer-dan";

    private String json(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    @Test
    @DisplayName("a claim can be lodged, assessed, approved and settled through the API")
    // Deliberately NOT @Transactional. A test-managed transaction would wrap the whole journey
    // and roll it back, and — worse — the outbox rows written by each request would never be
    // visible to the assertion below. The point of this test is that the events survive commit.
    void fullJourney() throws Exception {
        // --- claimant lodges the claim -------------------------------------------------
        String response = mockMvc.perform(post("/api/claimant/claims")
                        .header("X-User-Id", CLAIMANT)
                        .header("Idempotency-Key", "journey-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "policyNumber", "MOT-100234",
                                "type", "MOTOR",
                                "incidentDate", "2026-01-10",
                                "description", "Rear-ended at a roundabout.",
                                "location", "Parramatta NSW",
                                "estimatedLoss", "8400.00",
                                "currency", "AUD"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String claimId = objectMapper.readTree(response).get("id").asText();

        // A retry with the same key must not create a second claim for one incident.
        mockMvc.perform(post("/api/claimant/claims")
                        .header("X-User-Id", CLAIMANT)
                        .header("Idempotency-Key", "journey-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "policyNumber", "MOT-100234",
                                "type", "MOTOR",
                                "incidentDate", "2026-01-10",
                                "description", "Rear-ended at a roundabout.",
                                "location", "Parramatta NSW",
                                "estimatedLoss", "8400.00",
                                "currency", "AUD"))))
                .andExpect(jsonPath("$.id").value(claimId));

        mockMvc.perform(get("/api/claimant/claims").header("X-User-Id", CLAIMANT))
                .andExpect(jsonPath("$.length()").value(1));

        // --- it appears in the team's intake queue -------------------------------------
        mockMvc.perform(get("/api/staff/claims/queue"))
                .andExpect(jsonPath("$[?(@.id == '" + claimId + "')]").isNotEmpty());

        // --- officer triages, takes ownership and starts assessing ---------------------
        mockMvc.perform(post("/api/staff/claims/{id}/triage", claimId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", "9000.00", "currency", "AUD"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/staff/claims/{id}/assignment", claimId)
                        .header("X-User-Id", OFFICER))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/staff/claims/{id}/assessment", claimId))
                .andExpect(status().isNoContent());

        // --- exposure now reflects the reserve, not the claimant's estimate ------------
        mockMvc.perform(get("/api/manager/exposure"))
                .andExpect(jsonPath("$.totalOutstanding.amount").value(9000.0))
                .andExpect(jsonPath("$.openClaimCount").value(1));

        // --- officer asks a question; the claim parks on the claimant ------------------
        mockMvc.perform(post("/api/staff/claims/{id}/information-request", claimId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("text", "Please send the repairer's quote."))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/claimant/claims/{id}", claimId).header("X-User-Id", CLAIMANT))
                .andExpect(jsonPath("$.outstandingQuestion").value("Please send the repairer's quote."))
                .andExpect(jsonPath("$.summary.status").value("INFO_REQUESTED"));

        mockMvc.perform(get("/api/manager/workload"))
                .andExpect(jsonPath("$.awaitingClaimantCount").value(1));

        // --- claimant answers; officer approves and settles ---------------------------
        mockMvc.perform(post("/api/claimant/claims/{id}/information", claimId)
                        .header("X-User-Id", CLAIMANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("text", "Quote attached: $7,500."))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/staff/claims/{id}/approval", claimId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("amount", "7500.00", "currency", "AUD"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/staff/claims/{id}/settlement", claimId))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/staff/claims/{id}", claimId))
                .andExpect(jsonPath("$.summary.status").value("SETTLED"))
                .andExpect(jsonPath("$.settlementAmount.amount").value(7500.0));

        // --- the settled claim no longer carries exposure ------------------------------
        mockMvc.perform(get("/api/manager/exposure"))
                .andExpect(jsonPath("$.totalOutstanding.amount").value(0.0))
                .andExpect(jsonPath("$.openClaimCount").value(0));

        // --- every step left an event in the outbox, in order --------------------------
        List<String> eventTypes = entityManager
                .createQuery("select e from OutboxEventEntity e order by e.id asc", OutboxEventEntity.class)
                .getResultList()
                .stream()
                .map(OutboxEventEntity::getEventType)
                .toList();

        assertThat(eventTypes).containsExactly(
                "ClaimSubmitted", "ClaimTriaged", "ClaimAssigned", "AssessmentStarted",
                "InformationRequested", "InformationSupplied", "ClaimApproved", "ClaimSettled");

        // The payload is what a downstream projection will actually read, so it is worth
        // asserting that the claim id survived serialisation rather than just the type name.
        OutboxEventEntity first = entityManager
                .createQuery("select e from OutboxEventEntity e order by e.id asc", OutboxEventEntity.class)
                .setMaxResults(1)
                .getSingleResult();
        JsonNode payload = objectMapper.readTree(first.getPayload());
        assertThat(payload.get("claimId").get("value").asText()).isEqualTo(claimId);
        assertThat(first.getPublishedAt()).isNull();   // relay is off in this profile
    }
}
