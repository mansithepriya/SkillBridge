package com.skillbridge.web.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.skillbridge.service.ValidationException;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Validated payload for adding or upserting a weighted skill requirement on a project.
 */
public final class AddProjectRequirementRequest {

    @JsonProperty("skillName")
    @NotBlank(message = "Skill name is required.")
    @Size(max = 80, message = "Skill name must not exceed 80 characters.")
    private String skillName;

    @JsonProperty("category")
    @Size(max = 60, message = "Category must not exceed 60 characters.")
    private String category;

    @JsonProperty("minProficiency")
    @NotNull(message = "Minimum proficiency is required.")
    @Min(value = 1, message = "Minimum proficiency must be between 1 and 5.")
    @Max(value = 5, message = "Minimum proficiency must be between 1 and 5.")
    private Integer minProficiency;

    @JsonProperty("weight")
    @NotNull(message = "Weight is required.")
    @DecimalMin(value = "0.0", inclusive = false, message = "Weight must be greater than 0 and at most 10.0.")
    @DecimalMax(value = "10.0", message = "Weight must be between 0.5 and 10.0.")
    private Double weight;

    @JsonProperty("mandatory")
    private boolean mandatory;

    @JsonAnySetter
    void rejectUnknownField(String fieldName, Object ignoredValue) {
        throw new ValidationException("Protected or unrecognized field is not allowed: " + fieldName);
    }

    public String skillName() {
        return skillName;
    }

    public String category() {
        return category;
    }

    public Integer minProficiency() {
        return minProficiency;
    }

    public Double weight() {
        return weight;
    }

    public boolean mandatory() {
        return mandatory;
    }
}
