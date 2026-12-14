package com.skillbridge.web.dto;

import com.skillbridge.model.Project;
import com.skillbridge.model.SkillGapReport;

import java.util.List;
import java.util.Objects;

/**
 * Safe DTO representing a project team's current skill coverage and remaining gaps.
 */
public record TeamSkillGapResponse(
        long projectId,
        String projectTitle,
        String scopeTitle,
        double currentCoveragePercent,
        int totalRequirements,
        int fullyMetCount,
        List<TeamSkillGapItemResponse> uncoveredRequirements,
        String summary
) {

    public static TeamSkillGapResponse from(Project project, SkillGapReport report) {
        Objects.requireNonNull(project, "project must not be null");
        Objects.requireNonNull(report, "report must not be null");
        List<TeamSkillGapItemResponse> gaps = report.gaps().stream()
                .map(TeamSkillGapItemResponse::from)
                .toList();
        return new TeamSkillGapResponse(
                project.getId(),
                project.getTitle(),
                report.scopeTitle(),
                report.currentReadinessPercent(),
                report.totalRequirements(),
                report.fullyMetCount(),
                gaps,
                report.summary()
        );
    }
}
