package com.skillbridge.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Validated payload for student registration.
 * Client-supplied IDs or roles outside profile fields are ignored.
 */
public record RegisterRequest(
        @NotBlank(message = "Full name is required.")
        @Size(max = 120, message = "Full name must not exceed 120 characters.")
        String fullName,

        @NotBlank(message = "Email is required.")
        @Email(message = "Please enter a valid academic or personal email address.")
        @Size(max = 160, message = "Email must not exceed 160 characters.")
        String email,

        @NotBlank(message = "Password is required.")
        @Size(min = 6, max = 128, message = "Password must be between 6 and 128 characters.")
        String password,

        @NotBlank(message = "Department is required.")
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
