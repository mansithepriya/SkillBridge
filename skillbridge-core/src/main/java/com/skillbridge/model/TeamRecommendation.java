package com.skillbridge.model;

import java.util.List;

/**
 * Output of the Greedy Team Formation algorithm for a project.
 */
public record TeamRecommendation(
        Project project,
        double initialTeamCoveragePercent,
        double finalTeamCoveragePercent,
        List<TeamPickStep> steps,
        List<String> remainingUncoveredSkills
) {
}
