package com.skillbridge.web.dto;

import com.skillbridge.model.Skill;
import com.skillbridge.model.SkillGapItem;

import java.util.Objects;

/**
 * DTO representing one uncovered or under-leveled project skill requirement.
 */
public record TeamSkillGapItemResponse(
        long skillId,
        String skillName,
        String category,
        int currentLevel,
        int targetLevel,
        int levelGap,
        double weight,
        boolean mandatory,
        double potentialScoreGainPercent,
        String priorityLabel,
        String recommendation
) {

    public static TeamSkillGapItemResponse from(SkillGapItem item) {
        Objects.requireNonNull(item, "gapItem must not be null");
        Skill skill = Objects.requireNonNull(item.skill(), "skill must not be null");
        return new TeamSkillGapItemResponse(
                skill.getId(),
                skill.getName(),
                skill.getCategory(),
                item.currentLevel(),
                item.targetLevel(),
                item.levelGap(),
                item.weight(),
                item.mandatory(),
                item.potentialScoreGainPercent(),
                item.priorityLabel(),
                item.recommendation()
        );
    }
}
