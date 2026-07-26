package com.chubb.claims.domain;

import java.time.LocalDate;
import java.util.Objects;

/**
 * What the claimant told us happened. Immutable: if the claimant corrects their story,
 * that is a new fact on the claim timeline, not an edit that erases the original account.
 */
public record IncidentDetails(
        LocalDate incidentDate,
        String description,
        String location,
        Money estimatedLoss) {

    public static final int MAX_DESCRIPTION_LENGTH = 2000;

    public IncidentDetails {
        Objects.requireNonNull(incidentDate, "incident date must not be null");
        Objects.requireNonNull(estimatedLoss, "estimated loss must not be null");
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("incident description must not be blank");
        }
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException(
                    "incident description exceeds " + MAX_DESCRIPTION_LENGTH + " characters");
        }
        if (location == null || location.isBlank()) {
            throw new IllegalArgumentException("incident location must not be blank");
        }
        description = description.strip();
        location = location.strip();
    }

    /** Guard against back-dated data entry errors; validated against a caller-supplied "today". */
    public void requireNotInFuture(LocalDate today) {
        if (incidentDate.isAfter(today)) {
            throw new IllegalArgumentException("incident date must not be in the future: " + incidentDate);
        }
    }
}
