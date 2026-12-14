package com.skillbridge.web.dto;

import com.skillbridge.model.Skill;
import com.skillbridge.model.StudentSkill;

import java.util.Objects;

/**
 * Safe response DTO representing a student's proficiency-rated skill entry.
 */
public record StudentSkillResponse(
        long skillId,
        String skillName,
        String category,
        String description,
        int proficiencyLevel,
        String proficiencyLabel,
        double yearsExperience
) {

    public static StudentSkillResponse from(StudentSkill studentSkill) {
        Objects.requireNonNull(studentSkill, "studentSkill must not be null");
        Skill skill = Objects.requireNonNull(studentSkill.getSkill(), "skill must not be null");
        return new StudentSkillResponse(
                skill.getId(),
                skill.getName(),
                skill.getCategory(),
                skill.getDescription(),
                studentSkill.getProficiencyLevel(),
                studentSkill.getProficiencyLabel(),
                studentSkill.getYearsExperience()
        );
    }
}
