package com.skillbridge.web.dto;

import com.skillbridge.model.ProjectSkillRequirement;
import com.skillbridge.model.Skill;

import java.util.Objects;

/**
 * Safe response DTO for a weighted skill requirement attached to a project.
 */
public record ProjectRequirementResponse(
        long skillId,
        String skillName,
        String category,
        String description,
        int minProficiency,
        double weight,
        boolean mandatory
) {

    public static ProjectRequirementResponse from(ProjectSkillRequirement req) {
        Objects.requireNonNull(req, "requirement must not be null");
        Skill skill = Objects.requireNonNull(req.getSkill(), "skill must not be null");
        return new ProjectRequirementResponse(
                skill.getId(),
                skill.getName(),
                skill.getCategory(),
                skill.getDescription(),
                req.getMinProficiency(),
                req.getWeight(),
                req.isMandatory()
        );
    }
}
