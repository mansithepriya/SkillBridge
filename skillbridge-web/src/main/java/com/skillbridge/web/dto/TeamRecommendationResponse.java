package com.skillbridge.web.dto;

import com.skillbridge.model.Project;
import com.skillbridge.model.TeamRecommendation;

import java.util.List;
import java.util.Objects;

/**
 * Safe DTO representing the Greedy Team Formation output for an owned project.
 */
public record TeamRecommendationResponse(
        long projectId,
        String projectTitle,
        int openSlots,
        double initialTeamCoveragePercent,
        double finalTeamCoveragePercent,
        List<TeamPickStepResponse> recommendedTeam,
        List<String> remainingUncoveredSkills
) {

    public static TeamRecommendationResponse from(TeamRecommendation recommendation) {
        Objects.requireNonNull(recommendation, "recommendation must not be null");
        Project project = Objects.requireNonNull(recommendation.project(), "project must not be null");
        List<TeamPickStepResponse> steps = recommendation.steps().stream()
                .map(step -> TeamPickStepResponse.from(step, project))
                .toList();
        return new TeamRecommendationResponse(
                project.getId(),
                project.getTitle(),
                project.getOpenSlots(),
                recommendation.initialTeamCoveragePercent(),
                recommendation.finalTeamCoveragePercent(),
                steps,
                recommendation.remainingUncoveredSkills()
        );
    }
}
