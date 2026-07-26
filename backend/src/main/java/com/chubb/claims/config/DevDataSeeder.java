package com.chubb.claims.config;

import com.chubb.claims.application.ClaimApplicationService;
import com.chubb.claims.application.command.ClaimCommands;
import com.chubb.claims.domain.ClaimId;
import com.chubb.claims.domain.ClaimType;
import com.chubb.claims.domain.IncidentDetails;
import com.chubb.claims.domain.Money;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Seeds a handful of claims at different lifecycle stages so the dashboards and queues have
 * something in them the moment the app starts. Guarded by {@code claims.seed-data} and switched
 * off in tests, which build their own fixtures.
 */
@Configuration
@ConditionalOnProperty(name = "claims.seed-data", havingValue = "true", matchIfMissing = true)
public class DevDataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

    @Bean
    public ApplicationRunner seedClaims(ClaimApplicationService claims, Clock clock) {
        return args -> {
            LocalDate today = LocalDate.now(clock);

            // Sits in the intake queue, untouched.
            submit(claims, "MOT-100234", "claimant-anita", ClaimType.MOTOR,
                    today.minusDays(2), "Rear-ended at a roundabout in Parramatta.",
                    "Parramatta NSW", "8400.00");

            // Triaged and owned, mid-assessment.
            ClaimId assessing = submit(claims, "PRP-556677", "claimant-anita", ClaimType.PROPERTY,
                    today.minusDays(9), "Storm damage to roof tiles and guttering.",
                    "Chatswood NSW", "23150.00");
            claims.triage(new ClaimCommands.TriageClaim(assessing.toString(), Money.of("21000.00", "AUD")));
            claims.assign(new ClaimCommands.AssignClaim(assessing.toString(), "officer-dan"));
            claims.beginAssessment(assessing.toString());

            // Blocked on the claimant.
            ClaimId waiting = submit(claims, "MOT-778899", "claimant-hemal", ClaimType.MOTOR,
                    today.minusDays(14), "Hail damage across bonnet and roof.",
                    "Penrith NSW", "6100.00");
            claims.triage(new ClaimCommands.TriageClaim(waiting.toString(), Money.of("5800.00", "AUD")));
            claims.assign(new ClaimCommands.AssignClaim(waiting.toString(), "officer-dan"));
            claims.beginAssessment(waiting.toString());
            claims.requestInformation(new ClaimCommands.RequestInformation(
                    waiting.toString(), "Please upload the repairer's quote and photographs of the roof."));

            log.info("seeded demo claims; disable with claims.seed-data=false");
        };
    }

    private ClaimId submit(ClaimApplicationService claims, String policy, String claimant, ClaimType type,
                           LocalDate incidentDate, String description, String location, String estimate) {
        return claims.submitClaim(new ClaimCommands.SubmitClaim(
                policy, claimant, type,
                new IncidentDetails(incidentDate, description, location, Money.of(estimate, "AUD")),
                "seed-" + policy));
    }
}
