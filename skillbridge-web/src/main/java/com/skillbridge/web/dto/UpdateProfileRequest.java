package com.skillbridge.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Validated payload for updating the authenticated student's editable profile fields.
 * Protected fields such as student ID, email, and password hash are not accepted here.
 */
public record UpdateProfileRequest(
        @NotBlank(message = "Full name cannot be empty.")
        @Size(max = 120, message = "Full name must not exceed 120 characters.")
        String fullName,

        @NotBlank(message = "Department cannot be empty.")
        @Size(max = 100, message = "Department must not exceed 100 characters.")
        String department,

        @NotNull(message = "Academic year is required.")
        @Min(value = 1, message = "Academic year must be between 1 and 6.")
        @Max(value = 6, message = "Academic year must be between 1 and 6.")
        Integer academicYear,

        @NotNull(message = "Availability hours are required.")
        @Min(value = 1, message = "Availability hours must be between 1 and 60.")
        @Max(value = 60, message = "Availability hours must be between 1 and 60.")
        Integer availabilityHours,

        @Size(max = 80, message = "Preferred role must not exceed 80 characters.")
        String preferredRole,

        @Size(max = 2000, message = "Bio must not exceed 2000 characters.")
        String bio
) {
}
