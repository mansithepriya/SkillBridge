package com.skillbridge.web.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.skillbridge.model.Project;
import com.skillbridge.service.ValidationException;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Validated payload for updating an existing project's editable attributes.
 * Rejects attempts to supply protected fields such as ownerId or id.
 */
public final class UpdateProjectRequest {

    @JsonProperty("title")
    @NotBlank(message = "Project title cannot be blank.")
    @Size(max = 150, message = "Project title must not exceed 150 characters.")
    private String title;

    @JsonProperty("description")
    @NotBlank(message = "Project description is required.")
    @Size(max = 5000, message = "Project description must not exceed 5000 characters.")
    private String description;

    @JsonProperty("category")
    @Size(max = 80, message = "Category must not exceed 80 characters.")
    private String category;

    @JsonProperty("status")
    @NotNull(message = "Project status is required.")
    private Project.ProjectStatus status;

    @JsonProperty("maxTeamSize")
    @NotNull(message = "Max team size is required.")
    @Min(value = 2, message = "Max team size must be between 2 and 12.")
    @Max(value = 12, message = "Max team size must be between 2 and 12.")
    private Integer maxTeamSize;

    @JsonProperty("deadlineWeeks")
    @NotNull(message = "Deadline weeks is required.")
    @Min(value = 1, message = "Deadline weeks must be between 1 and 52.")
    @Max(value = 52, message = "Deadline weeks must be between 1 and 52.")
    private Integer deadlineWeeks;

    @JsonAnySetter
    void rejectUnknownField(String fieldName, Object ignoredValue) {
        throw new ValidationException("Protected or unrecognized field is not allowed: " + fieldName);
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public String category() {
        return category;
    }

    public Project.ProjectStatus status() {
        return status;
    }

    public Integer maxTeamSize() {
        return maxTeamSize;
    }

    public Integer deadlineWeeks() {
        return deadlineWeeks;
    }
}
