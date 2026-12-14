package com.skillbridge.web.dto;

import com.skillbridge.model.Skill;

import java.util.Objects;

/**
 * Safe response DTO representing a skill entry in the catalog.
 */
public record SkillCatalogResponse(
        long id,
        String name,
        String category,
        String description
) {

    public static SkillCatalogResponse from(Skill skill) {
        Objects.requireNonNull(skill, "skill must not be null");
        return new SkillCatalogResponse(
                skill.getId(),
                skill.getName(),
                skill.getCategory(),
                skill.getDescription()
        );
    }
}
