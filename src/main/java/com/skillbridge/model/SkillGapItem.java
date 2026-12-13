package com.skillbridge.model;

/**
 * Represents a single skill gap (either missing or below required proficiency).
 */
public record SkillGapItem(
        Skill skill,
        int currentLevel,
        int targetLevel,
        int levelGap,
        double weight,
        boolean mandatory,
        double potentialScoreGainPercent,
        String priorityLabel,
        String recommendation
) {
}
