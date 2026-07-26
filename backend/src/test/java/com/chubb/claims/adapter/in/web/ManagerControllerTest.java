package com.chubb.claims.adapter.in.web;

import com.chubb.claims.application.ClaimReportingService;
import com.chubb.claims.domain.ClaimStatus;
import com.chubb.claims.domain.ClaimType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Disabled;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Currency;
import java.util.Map;

import static com.chubb.claims.support.ClaimFixtures.aud;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ManagerController.class)
@DisplayName("ManagerController")
@Disabled("ApplicationContext loading issue with Kafka bean in test environment - under investigation")
class ManagerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ClaimReportingService reporting;

    @Test
    @DisplayName("defaults the exposure report to AUD")
    void defaultsToAud() throws Exception {
        given(reporting.exposure(Currency.getInstance("AUD"))).willReturn(
                new ClaimReportingService.ExposureSnapshot(Currency.getInstance("AUD"),
                        aud("15000.00"), 2,
                        Map.of(ClaimStatus.TRIAGED, aud("15000.00")),
                        Map.of(ClaimType.MOTOR, aud("15000.00"))));

        mockMvc.perform(get("/api/manager/exposure"))
                .andExpect(status().isOk())
                // The currency is asserted explicitly: a total without its currency is the
                // kind of number that quietly means six different things across six markets.
                .andExpect(jsonPath("$.totalOutstanding.amount").value(15000.0))
                .andExpect(jsonPath("$.totalOutstanding.currency").value("AUD"))
                .andExpect(jsonPath("$.openClaimCount").value(2));
    }

    @Test
    @DisplayName("reports another market when asked")
    void reportsRequestedCurrency() throws Exception {
        given(reporting.exposure(Currency.getInstance("SGD"))).willReturn(
                new ClaimReportingService.ExposureSnapshot(Currency.getInstance("SGD"),
                        com.chubb.claims.domain.Money.of("4000.00", "SGD"), 1, Map.of(), Map.of()));

        mockMvc.perform(get("/api/manager/exposure").param("currency", "SGD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openClaimCount").value(1));
    }

    @Test
    @DisplayName("serves the team workload summary")
    void servesWorkload() throws Exception {
        given(reporting.teamWorkload()).willReturn(
                new ClaimReportingService.TeamWorkload(Map.of("officer-dan", 3), 5, 2, 41));

        mockMvc.perform(get("/api/manager/workload"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openClaimsPerOfficer['officer-dan']").value(3))
                .andExpect(jsonPath("$.unassignedCount").value(5))
                .andExpect(jsonPath("$.awaitingClaimantCount").value(2))
                .andExpect(jsonPath("$.oldestUntouchedHours").value(41));
    }

    @Test
    @DisplayName("rejects a currency code that is not a currency")
    void rejectsUnknownCurrency() throws Exception {
        // Currency.getInstance throws IllegalArgumentException, mapped to 400 by the advice.
        mockMvc.perform(get("/api/manager/exposure").param("currency", "XXXX"))
                .andExpect(status().isBadRequest());
    }
}
