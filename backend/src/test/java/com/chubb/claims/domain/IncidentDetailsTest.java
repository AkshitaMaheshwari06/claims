package com.chubb.claims.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("IncidentDetails")
class IncidentDetailsTest {

    private static final LocalDate INCIDENT_DATE = LocalDate.of(2026, 3, 10);
    private static final Money LOSS = Money.of("500.00", "AUD");

    @Test
    @DisplayName("trims surrounding whitespace")
    void trimsInput() {
        IncidentDetails incident = new IncidentDetails(
                INCIDENT_DATE, "  Hit a kerb.  ", "  Bondi NSW ", LOSS);

        assertThat(incident.description()).isEqualTo("Hit a kerb.");
        assertThat(incident.location()).isEqualTo("Bondi NSW");
    }

    @Test
    @DisplayName("requires a description and a location")
    void requiresNarrative() {
        assertThatThrownBy(() -> new IncidentDetails(INCIDENT_DATE, "  ", "Bondi NSW", LOSS))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("description");

        assertThatThrownBy(() -> new IncidentDetails(INCIDENT_DATE, "Hit a kerb.", "", LOSS))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("location");
    }

    @Test
    @DisplayName("caps the description length")
    void capsDescriptionLength() {
        String tooLong = "x".repeat(IncidentDetails.MAX_DESCRIPTION_LENGTH + 1);

        // The column is 2000 characters; failing here gives a clear message instead of a
        // database truncation error three layers down.
        assertThatThrownBy(() -> new IncidentDetails(INCIDENT_DATE, tooLong, "Bondi NSW", LOSS))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("2000");
    }

    @Test
    @DisplayName("accepts an incident dated today")
    void acceptsToday() {
        IncidentDetails incident = new IncidentDetails(INCIDENT_DATE, "Hit a kerb.", "Bondi NSW", LOSS);

        // Boundary: something that happened this morning is a legitimate claim.
        incident.requireNotInFuture(INCIDENT_DATE);
    }

    @Test
    @DisplayName("rejects an incident dated after today")
    void rejectsFuture() {
        IncidentDetails incident = new IncidentDetails(INCIDENT_DATE, "Hit a kerb.", "Bondi NSW", LOSS);

        assertThatThrownBy(() -> incident.requireNotInFuture(INCIDENT_DATE.minusDays(1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("future");
    }

    @Test
    @DisplayName("requires a date and a loss estimate")
    void requiresDateAndLoss() {
        assertThatThrownBy(() -> new IncidentDetails(null, "Hit a kerb.", "Bondi NSW", LOSS))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new IncidentDetails(INCIDENT_DATE, "Hit a kerb.", "Bondi NSW", null))
                .isInstanceOf(NullPointerException.class);
    }
}
