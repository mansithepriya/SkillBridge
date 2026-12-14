package com.skillbridge.web.dto;

import com.skillbridge.model.Project;
import com.skillbridge.model.TeamPickStep;

import java.util.List;
import java.util.Objects;

/**
 * DTO representing one greedy team selection step.
 */
public record TeamPickStepResponse(
        int stepNumber,
        CandidateSummaryDto selectedCandidate,
        double individualMatchPercent,
        double marginalCoverageGainPercent,
        double cumulativeCoveragePercent,
        List<String> newlyCoveredSkills,
        String rationale
) {

    public static TeamPickStepResponse from(TeamPickStep step, Project project) {
        Objects.requireNonNull(step, "step must not be null");
        return new TeamPickStepResponse(
                step.stepNumber(),
                CandidateSummaryDto.from(step.selectedStudent(), project),
                step.individualMatchPercent(),
                step.marginalCoverageGainPercent(),
                step.cumulativeCoveragePercent(),
                step.newlyCoveredSkills(),
                step.rationale()
        );
    }
}
