package com.chubb.claims.adapter.in.web;

import com.chubb.claims.application.ClaimReportingService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Currency;

/**
 * Manager dashboard reads. Separated from the officer controller because the two have
 * different consumers, different caching characteristics, and — once real auth is wired in —
 * different authority.
 */
@RestController
@RequestMapping("/api/manager")
@Tag(name = "Manager", description = "Exposure and workload reporting")
public class ManagerController {

    private final ClaimReportingService reporting;

    public ManagerController(ClaimReportingService reporting) {
        this.reporting = reporting;
    }

    /** Outstanding liability for one market. Currency is explicit — six markets, six answers. */
    @GetMapping("/exposure")
    public ClaimReportingService.ExposureSnapshot exposure(
            @RequestParam(defaultValue = "AUD") String currency) {
        return reporting.exposure(Currency.getInstance(currency));
    }

    @GetMapping("/workload")
    public ClaimReportingService.TeamWorkload workload() {
        return reporting.teamWorkload();
    }
}
