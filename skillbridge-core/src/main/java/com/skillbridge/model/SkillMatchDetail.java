package com.skillbridge.model;

/**
 * Per-skill breakdown explaining how a student scored against a single project requirement.
 */
public record SkillMatchDetail(
        Skill skill,
        int studentLevel,
        int requiredLevel,
        double weight,
        boolean mandatory,
        double satisfactionRatio,
        double weightedContribution
) {
    public String statusLabel() {
        if (studentLevel <= 0) {
            return "Missing";
        }
        if (studentLevel >= requiredLevel) {
            return studentLevel > requiredLevel ? "Exceeds" : "Met";
        }
        return "Partial";
    }

    public String formatExplanation() {
        if (studentLevel <= 0) {
            return String.format("%s: Missing (need Lv %d, weight %.1f%s)",
                    skill.getName(), requiredLevel, weight, mandatory ? ", MANDATORY" : "");
        }
        return String.format("%s: Lv %d/%d (%.0f%%, weight %.1f%s)",
                skill.getName(), studentLevel, requiredLevel, satisfactionRatio * 100.0, weight,
                mandatory ? ", MANDATORY" : "");
    }
}
