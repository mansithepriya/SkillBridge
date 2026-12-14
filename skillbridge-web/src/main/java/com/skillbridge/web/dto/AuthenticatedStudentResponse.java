package com.skillbridge.web.dto;

import com.skillbridge.model.Student;

import java.util.Objects;

/**
 * Safe response DTO representing an authenticated or newly registered student.
 * Never exposes password hashes or internal persistence state.
 */
public record AuthenticatedStudentResponse(
        long id,
        String fullName,
        String email,
        String department,
        int academicYear,
        int availabilityHours,
        String preferredRole,
        String bio
) {

    public static AuthenticatedStudentResponse from(Student student) {
        Objects.requireNonNull(student, "student must not be null");
        return new AuthenticatedStudentResponse(
                student.getId(),
                student.getFullName(),
                student.getEmail(),
                student.getDepartment(),
                student.getAcademicYear(),
                student.getAvailabilityHours(),
                student.getPreferredRole(),
                student.getBio()
        );
    }
}
