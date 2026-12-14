package com.skillbridge.web.dto;

import com.skillbridge.model.Skill;
import com.skillbridge.model.SkillMatchDetail;

import java.util.Objects;

/**
 * Per-skill explanation DTO preserving exact proficiency, weight, and contribution metrics.
 */
public record SkillMatchDetailResponse(
        long skillId,
        String skillName,
        String category,
        int studentLevel,
        int requiredLevel,
        double weight,
        boolean mandatory,
        double satisfactionRatio,
        double weightedContribution,
        String statusLabel
) {

    public static SkillMatchDetailResponse from(SkillMatchDetail detail) {
        Objects.requireNonNull(detail, "detail must not be null");
        Skill skill = Objects.requireNonNull(detail.skill(), "skill must not be null");
        return new SkillMatchDetailResponse(
                skill.getId(),
                skill.getName(),
                skill.getCategory(),
                detail.studentLevel(),
                detail.requiredLevel(),
                detail.weight(),
                detail.mandatory(),
                detail.satisfactionRatio(),
                detail.weightedContribution(),
                detail.statusLabel()
        );
    }
}
