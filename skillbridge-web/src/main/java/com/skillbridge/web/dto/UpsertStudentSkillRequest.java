package com.skillbridge.web.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Validated payload for adding or updating a skill in the authenticated student's portfolio.
 */
public record UpsertStudentSkillRequest(
        @NotBlank(message = "Skill name is required.")
        @Size(max = 80, message = "Skill name must not exceed 80 characters.")
        String skillName,

        @Size(max = 60, message = "Category must not exceed 60 characters.")
        String category,

        @NotNull(message = "Proficiency level is required.")
        @Min(value = 1, message = "Proficiency level must be between 1 and 5.")
        @Max(value = 5, message = "Proficiency level must be between 1 and 5.")
        Integer proficiencyLevel,

        @NotNull(message = "Years of experience is required.")
        @DecimalMin(value = "0.0", message = "Years of experience must be 0 or greater.")
        @DecimalMax(value = "50.0", message = "Years of experience must not exceed 50.0.")
        Double yearsExperience
) {
}
