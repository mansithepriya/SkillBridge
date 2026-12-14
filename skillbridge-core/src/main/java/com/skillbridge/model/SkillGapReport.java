package com.skillbridge.model;

import java.util.List;

/**
 * Complete skill gap analysis report for either an individual student or an existing project team.
 */
public record SkillGapReport(
        String scopeTitle,
        double currentReadinessPercent,
        int totalRequirements,
        int fullyMetCount,
        List<SkillGapItem> gaps,
        String summary
) {
}
