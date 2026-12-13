package com.skillbridge.model;

import java.util.List;

/**
 * Represents one greedy selection step when assembling an optimal project team.
 */
public record TeamPickStep(
        int stepNumber,
        Student selectedStudent,
        double individualMatchPercent,
        double marginalCoverageGainPercent,
        double cumulativeCoveragePercent,
        List<String> newlyCoveredSkills,
        String rationale
) {
}
