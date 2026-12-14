package com.skillbridge.web.controller;

import com.skillbridge.model.DashboardSummary;
import com.skillbridge.service.DashboardService;
import com.skillbridge.web.dto.DashboardResponse;
import com.skillbridge.web.security.SkillBridgeUserPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated REST endpoint for the student's home dashboard summary,
 * reusing {@link DashboardService} without duplicating aggregation rules.
 */
@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping
    public ResponseEntity<DashboardResponse> getDashboard(
            @AuthenticationPrincipal SkillBridgeUserPrincipal principal) {
        if (principal == null) {
            throw new InsufficientAuthenticationException("Authentication is required.");
        }
        DashboardSummary summary = dashboardService.getDashboardSummary(principal.getStudentId());
        return ResponseEntity.ok(DashboardResponse.from(summary));
    }
}
